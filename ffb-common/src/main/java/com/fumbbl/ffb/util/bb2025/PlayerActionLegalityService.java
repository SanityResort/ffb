package com.fumbbl.ffb.util.bb2025;

import com.fumbbl.ffb.CardEffect;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.mechanics.GameMechanic;
import com.fumbbl.ffb.mechanics.Mechanic;
import com.fumbbl.ffb.mechanics.TtmMechanic;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Keyword;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.property.ISkillProperty;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.option.GameOptionId;
import com.fumbbl.ffb.option.UtilGameOption;
import com.fumbbl.ffb.util.ArrayTool;
import com.fumbbl.ffb.util.UtilCards;
import com.fumbbl.ffb.util.UtilPlayer;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Tells if a player may be activated with an action, i.e. if they have the required skill and are in a state that allows
 * the action.
 * <p>
 * Used by the client to offer the actions and by the server to verify the declared one. Actions that are never declared
 * at the start of an activation, like the actual throw after moving, are not legal. Changes of an already declared
 * action are not covered.
 */
public class PlayerActionLegalityService {

	private static final int FURIOUS_OUTBURST_RANGE = 3;
	private static final int BLASTIN_RANGE = 3;

	private final TurnActionLimitService turnActionLimitService = new TurnActionLimitService();
	private final SquigRageService squigRageService = new SquigRageService();

	public boolean isLegal(Game game, Player<?> player, PlayerAction playerAction) {
		if (player == null || playerAction == null || player.getTeam() != game.getActingTeam()
			|| !FieldCoordinateBounds.FIELD.isInBounds(game.getFieldModel().getPlayerCoordinate(player))) {
			return false;
		}
		PlayerState playerState = game.getFieldModel().getPlayerState(player);
		if (playerState == null || !playerState.isActive()
			|| !turnActionLimitService.isActionAvailable(game, player, playerAction)) {
			return false;
		}
		TurnMode turnMode = game.getTurnMode();
		if (turnMode == TurnMode.KICKOFF_RETURN || turnMode.isPassBlock()) {
			return playerAction == PlayerAction.MOVE && playerState.isAbleToMove();
		}

		boolean prone = playerState.getBase() == PlayerState.PRONE;
		boolean standing = playerState.getBase() == PlayerState.STANDING;
		switch (playerAction) {
			case MOVE:
				return playerState.isAbleToMove();
			case SQUIG_RAGE:
				return squigRageService.requiresRoll(game, player);
			case BLOCK:
				return canBlock(game, player, prone) && hasBlockableNeighbours(game, player, 1);
			case STAB:
				return canDeclareSpecialBlock(game, player, playerState, NamedProperties.providesStabBlockAlternative);
			case CHAINSAW:
				return canDeclareSpecialBlock(game, player, playerState, NamedProperties.providesChainsawBlockAlternative);
			case PROJECTILE_VOMIT:
				return canDeclareSpecialBlock(game, player, playerState,
					NamedProperties.canPerformArmourRollInsteadOfBlockThatMightFail);
			case BREATHE_FIRE:
				return canDeclareSpecialBlock(game, player, playerState,
					NamedProperties.canPerformArmourRollInsteadOfBlockThatMightFailWithTurnover);
			case CHOMP:
				return canChomp(game, player, prone);
			case MULTIPLE_BLOCK:
				return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventRegularBlockAction)
					&& hasMultipleBlock(player) && canActFromGround(player, prone)
					&& hasBlockableNeighbours(game, player, 2);
			case THE_FLASHING_BLADE:
				return !prone && isBlockActionAllowed(game)
					&& player.hasUnusedSkillProperty(NamedProperties.canStabAndMoveAfterwards)
					&& hasBlockableNeighbours(game, player, 1);
			case VICIOUS_VINES:
				return standing && isBlockActionAllowed(game)
					&& player.hasUnusedSkillProperty(NamedProperties.canBlockOverDistance)
					&& ArrayTool.isProvided(UtilPlayer.findBlockablePlayersTwoSquaresAway(game, otherTeam(game, player),
					coordinate(game, player)));
			case FURIOUS_OUTPBURST:
				return standing && player.hasUnusedSkillProperty(NamedProperties.canTeleportBeforeAndAfterAvRollAttack)
					&& ArrayTool.isProvided(UtilPlayer.findBlockablePlayers(game, otherTeam(game, player),
					coordinate(game, player), FURIOUS_OUTBURST_RANGE));
			case KICK_EM_BLOCK:
				return canKickDowned(player) && ArrayTool.isProvided(UtilPlayer.findAdjacentPronePlayers(game,
					otherTeam(game, player), coordinate(game, player)));
			case KICK_EM_BLITZ:
				return canKickDowned(player) && hasDownedOpponent(game, player);
			case BLITZ_MOVE:
				return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventRegularBlitzAction)
					&& (playerState.isAbleToMove() || playerState.isPinned());
			case FOUL_MOVE:
				return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventRegularFoulAction)
					&& gameMechanic(game).isFoulActionAllowed(turnMode) && hasDownedOpponent(game, player);
			case PASS_MOVE:
				return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventRegularPassAction)
					&& canGetBall(game, player, playerState);
			case HAND_OVER_MOVE:
				return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventRegularHandOverAction)
					&& canGetBall(game, player, playerState);
			case PUNT_MOVE:
				return has(player, NamedProperties.canPunt) && !has(player, NamedProperties.preventPuntAction)
					&& canGetBall(game, player, playerState) && (!prone || allowsSpecialActionsFromProne(game));
			case THROW_TEAM_MATE_MOVE:
				return canThrowTeamMate(game, player, playerState);
			case KICK_TEAM_MATE_MOVE:
				return canKickTeamMate(game, player, playerState);
			case THROW_BOMB:
				return canThrowBomb(game, player, playerState);
			case ALL_YOU_CAN_EAT:
				return turnMode == TurnMode.REGULAR && canThrowBomb(game, player, playerState)
					&& UtilCards.hasUnusedSkillWithProperty(player, NamedProperties.canUseThrowBombActionTwice);
			case THROW_KEG:
				return turnMode == TurnMode.REGULAR && standing
					&& UtilCards.hasUnusedSkillWithProperty(player, NamedProperties.canThrowKeg);
			case GAZE_MOVE:
				return gameMechanic(game).isGazeActionAllowed(game, player) && UtilPlayer.canGaze(game, player);
			case SECURE_THE_BALL:
				return canSecureTheBall(game, player);
			case STAND_UP:
				return canStandUp(player, prone);
			case STAND_UP_BLITZ:
				return canStandUp(player, prone) && has(player, NamedProperties.enableStandUpAndEndBlitzAction);
			case REMOVE_CONFUSION:
				return !prone && canRecover(player, playerState);
			case FORGO:
				return UtilGameOption.isOptionEnabled(game, GameOptionId.ENABLE_STALLING_CHECK)
					&& !playerState.isProneOrStunned()
					&& !squigRageService.isAwaitingActionDeclaration(game.getActingPlayer());
			case THEN_I_STARTED_BLASTIN:
				return UtilCards.hasUnusedSkillWithProperty(player, NamedProperties.canBlastRemotePlayer)
					&& hasOpponentInRange(game, player, BLASTIN_RANGE);
			default:
				return false;
		}
	}

	public boolean hasMultipleBlock(Player<?> player) {
		return Stream.of(NamedProperties.canBlockMoreThanOnce, NamedProperties.canBlockTwoAtOnce)
			.anyMatch(property -> UtilCards.hasSkillWithProperty(player, property)
				&& !UtilCards.hasSkillToCancelProperty(player, property));
	}

	private boolean canBlock(Game game, Player<?> player, boolean prone) {
		return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventRegularBlockAction)
			&& isBlockActionAllowed(game) && canActFromGround(player, prone);
	}

	private boolean canDeclareSpecialBlock(Game game, Player<?> player, PlayerState playerState, ISkillProperty property) {
		return isSpecialBlockAvailable(game, player, playerState.getBase() == PlayerState.PRONE)
			&& player.canDeclareSkillAction(property, playerState);
	}

	private boolean isSpecialBlockAvailable(Game game, Player<?> player, boolean prone) {
		return !prone && !has(player, NamedProperties.preventRegularBlockAction) && isBlockActionAllowed(game)
			&& hasBlockableNeighbours(game, player, 1);
	}

	private boolean canChomp(Game game, Player<?> player, boolean prone) {
		return isSpecialBlockAvailable(game, player, prone) && has(player, NamedProperties.canPinPlayers)
			&& Arrays.stream(blockableNeighbours(game, player))
			.anyMatch(opponent -> game.getFieldModel().notChomped(player, opponent));
	}

	private boolean canKickDowned(Player<?> player) {
		return UtilCards.hasUnusedSkillWithProperty(player, NamedProperties.canUseChainsawOnDownedOpponents)
			&& has(player, NamedProperties.blocksLikeChainsaw);
	}

	private boolean canGetBall(Game game, Player<?> player, PlayerState playerState) {
		if (canStabTeamMateForBall(game, player)) {
			return true;
		}
		return UtilPlayer.isBallAvailable(game, player)
			&& (playerState.isAbleToMove() || UtilPlayer.hasBall(game, player));
	}

	private boolean canStabTeamMateForBall(Game game, Player<?> player) {
		return UtilCards.hasUnusedSkillWithProperty(player, NamedProperties.canStabTeamMateForBall)
			&& Arrays.stream(UtilPlayer.findAdjacentBlockablePlayers(game, player.getTeam(), coordinate(game, player)))
			.anyMatch(teamMate -> UtilPlayer.hasBall(game, teamMate));
	}

	private boolean canThrowTeamMate(Game game, Player<?> player, PlayerState playerState) {
		TtmMechanic mechanic = game.getMechanic(Mechanic.Type.TTM);
		return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventThrowTeamMateAction)
			&& mechanic.canThrow(game, player)
			&& Arrays.stream(player.getTeam().getPlayers())
			.anyMatch(teamMate -> isOnPitch(game, teamMate) && mechanic.canBeThrown(game, teamMate))
			&& (playerState.isAbleToMove() || ArrayTool.isProvided(mechanic.findThrowableTeamMates(game, player)));
	}

	private boolean canKickTeamMate(Game game, Player<?> player, PlayerState playerState) {
		TtmMechanic mechanic = game.getMechanic(Mechanic.Type.TTM);
		return !isIllegallySubstituted(game, player) && !has(player, NamedProperties.preventKickTeamMateAction)
			&& gameMechanic(game).isKickTeamMateActionAllowed(game.getTurnMode())
			&& has(player, NamedProperties.canKickTeamMates)
			&& Arrays.stream(player.getTeam().getPlayers())
			.anyMatch(teamMate -> isOnPitch(game, teamMate) && mechanic.canBeKicked(game, teamMate))
			&& (playerState.isAbleToMove() || ArrayTool.isProvided(mechanic.findKickableTeamMates(game, player)));
	}

	private boolean canThrowBomb(Game game, Player<?> player, PlayerState playerState) {
		return !isIllegallySubstituted(game, player) && !playerState.isProneOrStunned()
			&& gameMechanic(game).isBombActionAllowed(game.getTurnMode())
			&& has(player, NamedProperties.enableThrowBombAction);
	}

	private boolean canSecureTheBall(Game game, Player<?> player) {
		FieldModel fieldModel = game.getFieldModel();
		return fieldModel.isBallInPlay() && fieldModel.isBallMoving() && fieldModel.getBallCoordinate() != null
			&& !has(player, NamedProperties.preventSecureTheBallAction)
			&& (player.getPosition() == null || !player.getPosition().getKeywords().contains(Keyword.BIG_GUY))
			&& !ArrayTool.isProvided(UtilPlayer.findPlayersWithTackleZonesTwoSquaresAway(game, otherTeam(game, player),
			fieldModel.getBallCoordinate()));
	}

	private boolean canStandUp(Player<?> player, boolean prone) {
		return prone && !has(player, NamedProperties.preventStandUpAction);
	}

	private boolean canRecover(Player<?> player, PlayerState playerState) {
		return playerState.isEyeGouged()
			|| (playerState.isConfused() && !has(player, NamedProperties.preventRecoverFromConcusionAction))
			|| (playerState.isHypnotized() && !has(player, NamedProperties.preventRecoverFromGazeAction));
	}

	private boolean canActFromGround(Player<?> player, boolean prone) {
		return !prone || has(player, NamedProperties.canStandUpForFree);
	}

	private boolean hasBlockableNeighbours(Game game, Player<?> player, int amount) {
		return blockableNeighbours(game, player).length >= amount;
	}

	private Player<?>[] blockableNeighbours(Game game, Player<?> player) {
		return UtilPlayer.findAdjacentBlockablePlayers(game, otherTeam(game, player), coordinate(game, player));
	}

	private boolean hasDownedOpponent(Game game, Player<?> player) {
		return Arrays.stream(otherTeam(game, player).getPlayers())
			.map(opponent -> game.getFieldModel().getPlayerState(opponent))
			.filter(Objects::nonNull)
			.anyMatch(PlayerState::canBeFouled);
	}

	private boolean hasOpponentInRange(Game game, Player<?> player, int range) {
		return Arrays.stream(otherTeam(game, player).getPlayers())
			.filter(opponent -> isOnPitch(game, opponent))
			.anyMatch(opponent -> coordinate(game, opponent).distanceInSteps(coordinate(game, player)) <= range);
	}

	private boolean isOnPitch(Game game, Player<?> player) {
		return FieldCoordinateBounds.FIELD.isInBounds(coordinate(game, player));
	}

	private boolean isIllegallySubstituted(Game game, Player<?> player) {
		return game.getFieldModel().hasCardEffect(player, CardEffect.ILLEGALLY_SUBSTITUTED);
	}

	private boolean allowsSpecialActionsFromProne(Game game) {
		return UtilGameOption.isOptionEnabled(game, GameOptionId.ALLOW_SPECIAL_ACTIONS_FROM_PRONE);
	}

	private boolean isBlockActionAllowed(Game game) {
		return gameMechanic(game).isBlockActionAllowed(game.getTurnMode());
	}

	private GameMechanic gameMechanic(Game game) {
		return game.getMechanic(Mechanic.Type.GAME);
	}

	private boolean has(Player<?> player, ISkillProperty property) {
		return player.hasSkillProperty(property);
	}

	private Team otherTeam(Game game, Player<?> player) {
		return game.getOtherTeam(player.getTeam());
	}

	private FieldCoordinate coordinate(Game game, Player<?> player) {
		return game.getFieldModel().getPlayerCoordinate(player);
	}
}
