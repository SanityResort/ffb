package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.DiceDecoration;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.BlockTarget;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.TargetSelectionState;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.property.ISkillProperty;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.net.commands.ClientCommandBlock;
import com.fumbbl.ffb.util.UtilCards;
import com.fumbbl.ffb.util.UtilPlayer;
import com.fumbbl.ffb.util.bb2025.SquigRageService;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Tells if the acting player may block a player chosen by the coach with their declared action.
 * <p>
 * Defenders set by the server itself, e.g. by Ball &amp; Chain or Frenzy, are not subject to these checks.
 */
public class BlockTargetService {

	private static final int MULTIPLE_BLOCK_TARGETS = 2;

	private final SquigRageService squigRageService = new SquigRageService();

	/**
	 * @return true if the declared action of the acting player allows to block the player with the given id right now.
	 * Does not check if a blitz is made against the declared blitz target.
	 */
	public boolean isValidTarget(Game game, String defenderId) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> attacker = actingPlayer.getPlayer();
		Player<?> defender = game.getPlayerById(defenderId);
		if (attacker == null || defender == null || attacker == defender || !allowsBlock(actingPlayer)) {
			return false;
		}

		FieldModel fieldModel = game.getFieldModel();
		FieldCoordinate coordinate = fieldModel.getPlayerCoordinate(attacker);
		PlayerAction playerAction = actingPlayer.getPlayerAction();
		Team otherTeam = game.getOtherTeam(attacker.getTeam());
		if (playerAction.isKickingDowned()) {
			return contains(UtilPlayer.findAdjacentPronePlayers(game, otherTeam, coordinate), defender);
		}
		if (playerAction == PlayerAction.VICIOUS_VINES) {
			return contains(UtilPlayer.findBlockablePlayersTwoSquaresAway(game, otherTeam, coordinate), defender);
		}
		if (playerAction == PlayerAction.CHOMP && !fieldModel.notChomped(attacker, defender)) {
			return false;
		}
		if (playerAction == PlayerAction.MAXIMUM_CARNAGE && defenderId.equals(game.getLastDefenderId())) {
			return false;
		}
		if (defender.getTeam() == attacker.getTeam() && !canBlockTeamMates(actingPlayer)) {
			return false;
		}
		return contains(UtilPlayer.findAdjacentBlockablePlayers(game, defender.getTeam(), coordinate), defender);
	}

	/**
	 * @return true if the acting player has the skill for the kind of attack requested, which is always the case for a
	 * regular block
	 */
	public boolean canUseAttack(Game game, ClientCommandBlock command) {
		Player<?> attacker = game.getActingPlayer().getPlayer();
		return attacker != null
			&& has(attacker, command.isUsingStab(), NamedProperties.canPerformArmourRollInsteadOfBlock)
			&& has(attacker, command.isUsingChainsaw(), NamedProperties.blocksLikeChainsaw)
			&& has(attacker, command.isUsingVomit(), NamedProperties.canPerformArmourRollInsteadOfBlockThatMightFail)
			&& has(attacker, command.isUsingBreatheFire(),
			NamedProperties.canPerformArmourRollInsteadOfBlockThatMightFailWithTurnover)
			&& has(attacker, command.isUsingChomp(), NamedProperties.canPinPlayers);
	}

	private boolean has(Player<?> player, boolean required, ISkillProperty property) {
		return !required || player.hasSkillProperty(property);
	}

	/**
	 * @return true if the acting player may block their declared blitz target and an additional block die would make a
	 * difference
	 */
	public boolean canAddBlockDie(Game game) {
		TargetSelectionState targetSelectionState = game.getFieldModel().getTargetSelectionState();
		if (targetSelectionState == null || !isValidTarget(game, targetSelectionState.getSelectedPlayerId())) {
			return false;
		}
		Player<?> defender = game.getPlayerById(targetSelectionState.getSelectedPlayerId());
		DiceDecoration diceDecoration =
			game.getFieldModel().getDiceDecoration(game.getFieldModel().getPlayerCoordinate(defender));
		if (diceDecoration == null) {
			return false;
		}
		int dice = diceDecoration.getNrOfDice();
		return dice == 1 || dice == 2
			|| (dice == 3 && UtilCards.hasUnusedSkillWithProperty(defender, NamedProperties.canMoveBeforeBeingBlocked));
	}

	/**
	 * @return true if the acting player performs a Multiple Block and may choose the player with the given id for it
	 */
	public boolean isValidMultipleBlockTarget(Game game, String defenderId) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> attacker = actingPlayer.getPlayer();
		Player<?> defender = game.getPlayerById(defenderId);
		return attacker != null && defender != null && actingPlayer.getPlayerAction() == PlayerAction.MULTIPLE_BLOCK
			&& !actingPlayer.hasBlocked() && hasMultipleBlock(attacker)
			&& contains(UtilPlayer.findAdjacentBlockablePlayers(game, game.getOtherTeam(attacker.getTeam()),
			game.getFieldModel().getPlayerCoordinate(attacker)), defender);
	}

	/**
	 * @return true if the given targets are two different players the acting player may choose for a Multiple Block
	 */
	public boolean areValidMultipleBlockTargets(Game game, List<BlockTarget> targets) {
		return targets != null && targets.size() == MULTIPLE_BLOCK_TARGETS
			&& targets.stream().allMatch(target -> target != null && target.getKind() != null
			&& isValidMultipleBlockTarget(game, target.getPlayerId()))
			&& targets.stream().map(BlockTarget::getPlayerId).distinct().count() == MULTIPLE_BLOCK_TARGETS;
	}

	/**
	 * @return the given targets with the states the players are actually in, as the ones sent by the client can not be
	 * trusted
	 */
	public List<BlockTarget> withActualPlayerStates(Game game, List<BlockTarget> targets) {
		return targets.stream().map(target -> new BlockTarget(target.getPlayerId(), target.getKind(),
			game.getFieldModel().getPlayerState(game.getPlayerById(target.getPlayerId()))
				.changeSelectedStabTarget(false).changeSelectedBlockTarget(false))).collect(Collectors.toList());
	}

	public boolean hasMultipleBlock(Player<?> player) {
		return Stream.of(NamedProperties.canBlockMoreThanOnce, NamedProperties.canBlockTwoAtOnce)
			.anyMatch(property -> UtilCards.hasSkillWithProperty(player, property)
				&& !UtilCards.hasSkillToCancelProperty(player, property));
	}

	private boolean allowsBlock(ActingPlayer actingPlayer) {
		PlayerAction playerAction = actingPlayer.getPlayerAction();
		if (playerAction == null) {
			return false;
		}
		switch (playerAction) {
			case BLITZ_MOVE:
			case KICK_EM_BLITZ:
				return !actingPlayer.hasBlocked();
			case BLITZ:
			case KICK_EM_BLOCK:
			case MULTIPLE_BLOCK:
			case MAXIMUM_CARNAGE:
			case PUTRID_REGURGITATION_BLITZ:
			case PUTRID_REGURGITATION_BLOCK:
			case THE_FLASHING_BLADE:
				return true;
			default:
				return playerAction.isBlockOrSpecialAction();
		}
	}

	private boolean canBlockTeamMates(ActingPlayer actingPlayer) {
		return actingPlayer.getPlayer().hasSkillProperty(NamedProperties.canBlockSameTeamPlayer)
			&& !squigRageService.isBlockActionForcedBySquigRage(actingPlayer);
	}

	private boolean contains(Player<?>[] players, Player<?> player) {
		return Arrays.stream(players).anyMatch(candidate -> candidate == player);
	}
}
