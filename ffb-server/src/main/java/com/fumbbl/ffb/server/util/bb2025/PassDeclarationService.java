package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.PassingDistance;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.mechanics.Mechanic;
import com.fumbbl.ffb.mechanics.PassMechanic;
import com.fumbbl.ffb.mechanics.PassRangeService;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.util.UtilPlayer;

import java.util.Arrays;

/**
 * Tells if the acting player may throw or hand over the ball (or throw a bomb) with their declared action, and if a
 * target is legal for a dump-off.
 */
public class PassDeclarationService {

	private final PassRangeService passRangeService = new PassRangeService();

	/**
	 * @return the action a pass command is performed with, based on the declared action of the acting player, null if the
	 * declared action is not a pass at all
	 */
	public PlayerAction passAction(ActingPlayer actingPlayer) {
		PlayerAction playerAction = actingPlayer.getPlayerAction();
		if (actingPlayer.getPlayer() == null || playerAction == null) {
			return null;
		}
		switch (playerAction) {
			case PASS:
			case PASS_MOVE:
				return PlayerAction.PASS;
			case HAIL_MARY_PASS:
			case THROW_BOMB:
			case HAIL_MARY_BOMB:
				return playerAction;
			default:
				return null;
		}
	}

	/**
	 * @return true if the acting player declared a pass or bomb and may perform it at the given square
	 */
	public boolean isPassAllowed(Game game, FieldCoordinate target) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> thrower = actingPlayer.getPlayer();
		PlayerAction action = passAction(actingPlayer);
		if (action == null || !FieldCoordinateBounds.FIELD.isInBounds(target)) {
			return false;
		}
		boolean hailMary = action == PlayerAction.HAIL_MARY_PASS || action == PlayerAction.HAIL_MARY_BOMB;
		if (hailMary && !thrower.hasSkillProperty(NamedProperties.canPassToAnySquare)) {
			return false;
		}
		boolean bomb = action == PlayerAction.THROW_BOMB || action == PlayerAction.HAIL_MARY_BOMB;
		return (bomb ? canThrowBomb(game, thrower) : UtilPlayer.hasBall(game, thrower))
			&& passRangeService.isInRange(game, thrower, target, action);
	}

	/**
	 * @return true if the acting player declared a hand-over and may hand the ball to the player with the given id, who
	 * may also be an opponent
	 */
	public boolean isHandOverAllowed(Game game, String catcherId) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		Player<?> thrower = actingPlayer.getPlayer();
		Player<?> catcher = game.getPlayerById(catcherId);
		PlayerAction action = actingPlayer.getPlayerAction();
		if (catcher == null || (action != PlayerAction.HAND_OVER && action != PlayerAction.HAND_OVER_MOVE)
			|| !UtilPlayer.hasBall(game, thrower)) {
			return false;
		}
		FieldModel fieldModel = game.getFieldModel();
		return Arrays.asList(UtilPlayer.findAdjacentPlayersWithTacklezones(game, catcher.getTeam(),
			fieldModel.getPlayerCoordinate(thrower), false)).contains(catcher);
	}

	/**
	 * @return true if the player using Dump-Off may throw the ball to the given square
	 */
	public boolean isDumpOffAllowed(Game game, FieldCoordinate target) {
		Player<?> thrower = game.getThrower();
		if (game.getThrowerAction() != PlayerAction.DUMP_OFF || !FieldCoordinateBounds.FIELD.isInBounds(target)
			|| !UtilPlayer.hasBall(game, thrower)) {
			return false;
		}
		PassMechanic mechanic = game.getMechanic(Mechanic.Type.PASS);
		return mechanic.findPassingDistance(game, game.getFieldModel().getPlayerCoordinate(thrower), target, false)
			== PassingDistance.QUICK_PASS;
	}

	// a bomb that has been caught may be thrown again by any player
	private boolean canThrowBomb(Game game, Player<?> thrower) {
		return game.getTurnMode().isBombTurn() || thrower.hasSkillProperty(NamedProperties.enableThrowBombAction);
	}
}
