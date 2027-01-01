package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.mechanics.Mechanic;
import com.fumbbl.ffb.mechanics.TtmMechanic;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.util.UtilCards;
import com.fumbbl.ffb.util.UtilPlayer;

import java.util.Arrays;

/**
 * Tells if the acting player may perform their declared action against a player chosen by the coach. Blocks are covered
 * by {@link BlockTargetService}, passes by {@link PassDeclarationService}.
 */
public class ActionTargetService {

	private static final int KEG_RANGE = 3;

	public boolean canFoul(Game game, String defenderId, boolean usingChainsaw) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> fouler = actingPlayer.getPlayer();
		Player<?> defender = game.getPlayerById(defenderId);
		return fouler != null && defender != null && !actingPlayer.hasFouled()
			&& isAction(actingPlayer, PlayerAction.FOUL, PlayerAction.FOUL_MOVE)
			&& !defender.hasSkillProperty(NamedProperties.preventBeingFouled)
			&& (!usingChainsaw || fouler.hasSkillProperty(NamedProperties.providesChainsawFoulingAlternative))
			&& contains(UtilPlayer.findAdjacentPronePlayers(game, otherTeam(game, fouler), coordinate(game, fouler)),
			defender);
	}

	public boolean canGaze(Game game, String victimId) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> player = actingPlayer.getPlayer();
		Player<?> victim = game.getPlayerById(victimId);
		return player != null && victim != null && isAction(actingPlayer, PlayerAction.GAZE, PlayerAction.GAZE_MOVE)
			&& UtilCards.hasUnusedSkillWithProperty(actingPlayer, NamedProperties.inflictsConfusion)
			&& contains(UtilPlayer.findAdjacentPlayersWithTacklezones(game, otherTeam(game, player),
			coordinate(game, player), false), victim);
	}

	/**
	 * @return true if the acting player may pick up the team-mate with the given id in order to throw or kick them
	 */
	public boolean canPickUpTeamMate(Game game, String teamMateId, boolean kick) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> thrower = actingPlayer.getPlayer();
		Player<?> teamMate = game.getPlayerById(teamMateId);
		if (thrower == null || teamMate == null || thrower == teamMate) {
			return false;
		}
		TtmMechanic mechanic = game.getMechanic(Mechanic.Type.TTM);
		if (kick) {
			return isAction(actingPlayer, PlayerAction.KICK_TEAM_MATE, PlayerAction.KICK_TEAM_MATE_MOVE)
				&& thrower.hasSkillProperty(NamedProperties.canKickTeamMates)
				&& contains(mechanic.findKickableTeamMates(game, thrower), teamMate);
		}
		return isAction(actingPlayer, PlayerAction.THROW_TEAM_MATE, PlayerAction.THROW_TEAM_MATE_MOVE)
			&& mechanic.canThrow(game, thrower)
			&& contains(mechanic.findThrowableTeamMates(game, thrower), teamMate);
	}

	public boolean canThrowKeg(Game game, String targetId) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> thrower = actingPlayer.getPlayer();
		Player<?> target = game.getPlayerById(targetId);
		if (thrower == null || target == null || target.getTeam() == thrower.getTeam()
			|| !isAction(actingPlayer, PlayerAction.THROW_KEG)
			|| !UtilCards.hasUnusedSkillWithProperty(actingPlayer, NamedProperties.canThrowKeg)) {
			return false;
		}
		FieldModel fieldModel = game.getFieldModel();
		FieldCoordinate targetCoordinate = fieldModel.getPlayerCoordinate(target);
		return FieldCoordinateBounds.FIELD.isInBounds(targetCoordinate)
			&& targetCoordinate.distanceInSteps(coordinate(game, thrower)) <= KEG_RANGE
			&& fieldModel.getPlayerState(target).getBase() == PlayerState.STANDING;
	}

	/**
	 * @return true if the player with the given id may be declared as the target of a blitz by the acting player
	 */
	public boolean canBeBlitzed(Game game, String targetId) {
		Player<?> blitzer = game.getActingPlayer().getPlayer();
		Player<?> target = game.getPlayerById(targetId);
		if (blitzer == null || target == null || target.getTeam() == blitzer.getTeam()) {
			return false;
		}
		PlayerState targetState = game.getFieldModel().getPlayerState(target);
		return FieldCoordinateBounds.FIELD.isInBounds(coordinate(game, target)) && targetState != null
			&& targetState.canBeBlocked();
	}

	private boolean isAction(ActingPlayer actingPlayer, PlayerAction... allowed) {
		return Arrays.asList(allowed).contains(actingPlayer.getPlayerAction());
	}

	private Team otherTeam(Game game, Player<?> player) {
		return game.getOtherTeam(player.getTeam());
	}

	private FieldCoordinate coordinate(Game game, Player<?> player) {
		return game.getFieldModel().getPlayerCoordinate(player);
	}

	private boolean contains(Player<?>[] players, Player<?> player) {
		return Arrays.asList(players).contains(player);
	}
}
