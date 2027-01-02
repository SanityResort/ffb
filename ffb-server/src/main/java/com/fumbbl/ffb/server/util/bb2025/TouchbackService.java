package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.property.NamedProperties;

import java.util.Arrays;

/**
 * Decides where the ball can be placed in case of a touchback.
 */
public class TouchbackService {

	/**
	 * @return whether the receiving team may place the ball on the given square. This has to be the square of one of its
	 * players who can hold the ball. Without such a player it can be any square on the pitch.
	 */
	public boolean isLegalTarget(Game game, FieldCoordinate target) {
		if (!FieldCoordinateBounds.FIELD.isInBounds(target)) {
			return false;
		}
		Team receivingTeam = game.getOtherTeam(game.getActingTeam());
		return canReceive(game, receivingTeam, game.getFieldModel().getPlayer(target))
			|| Arrays.stream(receivingTeam.getPlayers()).noneMatch(player -> canReceive(game, receivingTeam, player));
	}

	private boolean canReceive(Game game, Team receivingTeam, Player<?> player) {
		return player != null && receivingTeam.hasPlayer(player)
			&& FieldCoordinateBounds.FIELD.isInBounds(game.getFieldModel().getPlayerCoordinate(player))
			&& game.getFieldModel().getPlayerState(player).hasTacklezones()
			&& !player.hasSkillProperty(NamedProperties.preventHoldBall);
	}
}
