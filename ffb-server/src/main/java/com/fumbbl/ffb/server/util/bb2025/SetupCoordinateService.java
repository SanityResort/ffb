package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TeamSetup;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.util.UtilBox;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Decides which squares a team may use while setting up and applies the coordinates a client sends for several players.
 * Clients always see their own team as the home team, so their coordinates are mirrored for the away team.
 */
public class SetupCoordinateService {

	/**
	 * @return the coordinate as used by the server, null if there is no coordinate
	 */
	public FieldCoordinate toServerCoordinate(Game game, Team team, FieldCoordinate clientCoordinate) {
		if (clientCoordinate == null || team == game.getTeamHome()) {
			return clientCoordinate;
		}
		return clientCoordinate.transform();
	}

	/**
	 * @return whether the coordinate is in the half or in the reserves of the given team
	 */
	public boolean isLegalCoordinate(Game game, Team team, FieldCoordinate coordinate) {
		if (coordinate == null) {
			return false;
		}
		boolean homeTeam = team == game.getTeamHome();
		FieldCoordinateBounds ownHalf = homeTeam ? FieldCoordinateBounds.HALF_HOME : FieldCoordinateBounds.HALF_AWAY;
		int ownReserves = homeTeam ? FieldCoordinate.RSV_HOME_X : FieldCoordinate.RSV_AWAY_X;
		return ownHalf.isInBounds(coordinate) || (coordinate.getX() == ownReserves && coordinate.getY() >= 0);
	}

	/**
	 * Moves the players of the acting team to the coordinates sent by their client. Entries that are not legal are left
	 * out and the client is sent the actual position of those players.
	 *
	 * @param selectable whether the coach may currently move the player
	 * @return false if any entry was left out
	 */
	public boolean applyCoordinates(Game game, Map<String, FieldCoordinate> clientCoordinates,
		Predicate<Player<?>> selectable) {
		Team team = game.getActingTeam();
		FieldModel fieldModel = game.getFieldModel();
		Map<Player<?>, FieldCoordinate> moves = new HashMap<>();
		Set<Player<?>> ignoredPlayers = new HashSet<>();
		Set<FieldCoordinate> targets = new HashSet<>();
		boolean allKnown = true;

		for (Map.Entry<String, FieldCoordinate> entry : clientCoordinates.entrySet()) {
			Player<?> player = game.getPlayerById(entry.getKey());
			if (player == null || !team.hasPlayer(player)) {
				allKnown = false;
				continue;
			}
			FieldCoordinate coordinate = toServerCoordinate(game, team, entry.getValue());
			if (FieldCoordinate.equals(coordinate, fieldModel.getPlayerCoordinate(player))) {
				continue;
			}
			if (fieldModel.getPlayerState(player).canBeMovedDuringSetup() && selectable.test(player)
				&& isLegalCoordinate(game, team, coordinate) && (coordinate.isBoxCoordinate() || targets.add(coordinate))) {
				moves.put(player, coordinate);
			} else {
				ignoredPlayers.add(player);
			}
		}

		removeMovesToTakenSquares(fieldModel, moves, ignoredPlayers);
		move(game, moves);
		ignoredPlayers.forEach(fieldModel::sendPosition);
		return allKnown && ignoredPlayers.isEmpty();
	}

	/**
	 * @return a copy of the setup without players placed on squares that are not legal or used twice, as saved setups
	 * might have been stored without any validation
	 */
	public TeamSetup removeIllegalCoordinates(TeamSetup teamSetup) {
		TeamSetup legalSetup = new TeamSetup();
		legalSetup.setName(teamSetup.getName());
		legalSetup.setTeamId(teamSetup.getTeamId());
		Set<FieldCoordinate> targets = new HashSet<>();
		for (int playerNumber : teamSetup.getPlayerNumbers()) {
			// setups are always stored as seen by the client
			FieldCoordinate coordinate = teamSetup.getCoordinate(playerNumber);
			if (FieldCoordinateBounds.HALF_HOME.isInBounds(coordinate) && targets.add(coordinate)) {
				legalSetup.addCoordinate(coordinate, playerNumber);
			}
		}
		return legalSetup;
	}

	// a player can take the square of another one if that one moves as well. Leaving out a move can block the next one
	private void removeMovesToTakenSquares(FieldModel fieldModel, Map<Player<?>, FieldCoordinate> moves,
		Set<Player<?>> ignoredPlayers) {
		boolean removed = true;
		while (removed) {
			removed = false;
			for (Player<?> player : new HashSet<>(moves.keySet())) {
				FieldCoordinate target = moves.get(player);
				Player<?> occupant = fieldModel.getPlayer(target);
				if (!target.isBoxCoordinate() && occupant != null && !moves.containsKey(occupant)) {
					moves.remove(player);
					ignoredPlayers.add(player);
					removed = true;
				}
			}
		}
	}

	private void move(Game game, Map<Player<?>, FieldCoordinate> moves) {
		FieldModel fieldModel = game.getFieldModel();
		moves.forEach((player, target) -> {
			if (!target.isBoxCoordinate()) {
				fieldModel.setPlayerCoordinate(player, target);
				setBase(fieldModel, player, PlayerState.STANDING);
			}
		});
		moves.forEach((player, target) -> {
			if (target.isBoxCoordinate()) {
				setBase(fieldModel, player, PlayerState.RESERVE);
				if (fieldModel.getPlayer(target) == null) {
					fieldModel.setPlayerCoordinate(player, target);
				} else {
					// the position inside the box does not matter, so use the next free one
					UtilBox.putPlayerIntoBox(game, player);
				}
			}
		});
	}

	private void setBase(FieldModel fieldModel, Player<?> player, int base) {
		fieldModel.setPlayerState(player, fieldModel.getPlayerState(player).changeBase(base).changeActive(true));
	}
}
