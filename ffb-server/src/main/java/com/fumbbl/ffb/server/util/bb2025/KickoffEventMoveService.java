package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Decides which moves are allowed during the kickoff events High Kick and Quick Snap.
 */
public class KickoffEventMoveService {

	/**
	 * @return the coordinates of all players of the acting team that are on the pitch and not marked
	 */
	public Map<String, FieldCoordinate> findOpenPlayers(Game game) {
		Map<String, FieldCoordinate> openPlayers = new HashMap<>();
		for (Player<?> player : game.getActingTeam().getPlayers()) {
			if (isOpenOnPitch(game.getFieldModel(), player)) {
				openPlayers.put(player.getId(), game.getFieldModel().getPlayerCoordinate(player));
			}
		}
		return openPlayers;
	}

	/**
	 * One player may be placed under the ball. To select a different one the player has to return to their square first.
	 *
	 * @param openPlayers the squares of the open players at the start of the event
	 * @return the reason to reject the move, empty if it is allowed
	 */
	public Optional<String> findHighKickRejection(Game game, Player<?> player, FieldCoordinate target,
		Map<String, FieldCoordinate> openPlayers) {
		if (!openPlayers.containsKey(player.getId())) {
			return Optional.of("player is not an open player on the pitch");
		}
		if (!target.equals(game.getFieldModel().getBallCoordinate()) && !target.equals(openPlayers.get(player.getId()))) {
			return Optional.of("square is neither the one of the ball nor the original one of the player");
		}
		return Optional.empty();
	}

	/**
	 * @return the reason to reject the move, empty if it is allowed
	 */
	public Optional<String> findQuickSnapRejection(Game game, Player<?> player, FieldCoordinate target) {
		FieldModel fieldModel = game.getFieldModel();
		FieldCoordinate start = fieldModel.getPlayerCoordinate(player);
		if (target.equals(start)) {
			return Optional.empty();
		}
		if (!isOpenOnPitch(fieldModel, player)) {
			return Optional.of("player is not an open player on the pitch or was already moved");
		}
		if (!FieldCoordinateBounds.FIELD.isInBounds(target) || !target.isAdjacent(start)) {
			return Optional.of("square is not adjacent to the player");
		}
		return Optional.empty();
	}

	private boolean isOpenOnPitch(FieldModel fieldModel, Player<?> player) {
		return FieldCoordinateBounds.FIELD.isInBounds(fieldModel.getPlayerCoordinate(player))
			&& fieldModel.getPlayerState(player).isActive();
	}
}
