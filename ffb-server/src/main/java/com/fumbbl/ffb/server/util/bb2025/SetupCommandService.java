package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TeamSetup;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.net.commands.ClientCommandSetupPlayer;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.db.DbStatementId;
import com.fumbbl.ffb.server.db.query.DbTeamSetupsQuery;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.step.UtilServerSteps;
import com.fumbbl.ffb.util.UtilBox;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Validates and executes the commands a coach sends to place players.
 */
public class SetupCommandService {

	private final SetupCoordinateService setupCoordinateService = new SetupCoordinateService();

	/**
	 * Checks everything that applies to all commands placing a player, no matter if during setup or a kickoff event.
	 *
	 * @return the reason to reject the command, empty if the coach may send it
	 */
	public Optional<String> findCommandRejection(GameState gameState, ReceivedCommand receivedCommand) {
		Game game = gameState.getGame();
		ClientCommandSetupPlayer command = (ClientCommandSetupPlayer) receivedCommand.getCommand();
		if (!UtilServerSteps.checkCommandIsFromCurrentPlayer(gameState, receivedCommand)) {
			return Optional.of("not sent by the active coach");
		}
		Player<?> player = game.getPlayerById(command.getPlayerId());
		if (player == null || !game.getActingTeam().hasPlayer(player)) {
			return Optional.of("player is not in the active team");
		}
		FieldCoordinate coordinate = findCoordinate(game, command);
		if (coordinate == null) {
			return Optional.of("no square given");
		}
		Player<?> occupant = game.getFieldModel().getPlayer(coordinate);
		if (occupant != null && occupant != player) {
			return Optional.of("square is taken by another player");
		}
		return Optional.empty();
	}

	/**
	 * @param selectable whether the coach may currently move the player
	 * @return the reason to reject the command, empty if the player may be placed on the square during setup
	 */
	public Optional<String> findSetupRejection(GameState gameState, ReceivedCommand receivedCommand,
		Predicate<Player<?>> selectable) {
		Optional<String> commandRejection = findCommandRejection(gameState, receivedCommand);
		if (commandRejection.isPresent()) {
			return commandRejection;
		}
		Game game = gameState.getGame();
		ClientCommandSetupPlayer command = (ClientCommandSetupPlayer) receivedCommand.getCommand();
		Player<?> player = game.getPlayerById(command.getPlayerId());
		if (!game.getFieldModel().getPlayerState(player).canBeMovedDuringSetup() || !selectable.test(player)) {
			return Optional.of("player can not be set up");
		}
		if (!setupCoordinateService.isLegalCoordinate(game, game.getActingTeam(), findCoordinate(game, command))) {
			return Optional.of("square is neither in the own half nor in the reserves");
		}
		return Optional.empty();
	}

	/**
	 * Executes a command that was accepted before.
	 */
	public void placePlayer(Game game, ClientCommandSetupPlayer command) {
		Player<?> player = game.getPlayerById(command.getPlayerId());
		FieldModel fieldModel = game.getFieldModel();
		FieldCoordinate coordinate = findCoordinate(game, command);
		if (coordinate.equals(fieldModel.getPlayerCoordinate(player))) {
			// happens if the player was picked up and dropped again, the client still needs the state of the player
			fieldModel.sendPosition(player);
			return;
		}
		PlayerState playerState = fieldModel.getPlayerState(player);
		if (coordinate.isBoxCoordinate()) {
			fieldModel.setPlayerState(player, playerState.changeBase(PlayerState.RESERVE));
		} else if (game.getTurnMode() == TurnMode.QUICK_SNAP) {
			fieldModel.setPlayerState(player, playerState.changeBase(PlayerState.STANDING).changeActive(false));
		} else {
			fieldModel.setPlayerState(player, playerState.changeBase(PlayerState.STANDING).changeActive(true), true);
		}
		fieldModel.setPlayerCoordinate(player, coordinate);
	}

	/**
	 * The client already shows the player on the new square when sending the command, so send the actual position of all
	 * affected players after rejecting it. Does nothing if the command was sent by the coach of the other team.
	 */
	public void resendPositions(GameState gameState, ReceivedCommand receivedCommand) {
		Game game = gameState.getGame();
		ClientCommandSetupPlayer command = (ClientCommandSetupPlayer) receivedCommand.getCommand();
		Player<?> player = game.getPlayerById(command.getPlayerId());
		if (player == null || !UtilServerSteps.checkCommandIsFromPlayerTeam(gameState, receivedCommand, player)) {
			return;
		}
		FieldModel fieldModel = game.getFieldModel();
		fieldModel.sendPosition(player);
		Player<?> occupant = fieldModel.getPlayer(findCoordinate(game, command));
		if (occupant != player) {
			fieldModel.sendPosition(occupant);
		}
	}

	/**
	 * @return the square the player is placed on, as used by the server
	 */
	public FieldCoordinate findCoordinate(Game game, ClientCommandSetupPlayer command) {
		Team team = game.getTeamHome().hasPlayer(game.getPlayerById(command.getPlayerId()))
			? game.getTeamHome() : game.getTeamAway();
		return setupCoordinateService.toServerCoordinate(game, team, command.getCoordinate());
	}

	/**
	 * Places the players of the active team as stored in the saved setup, players without a legal square are put into the
	 * reserves.
	 */
	public void loadTeamSetup(GameState gameState, String setupName) {
		Game game = gameState.getGame();
		DbTeamSetupsQuery teamSetupQuery = (DbTeamSetupsQuery) gameState.getServer().getDbQueryFactory()
			.getStatement(DbStatementId.TEAM_SETUPS_QUERY);
		TeamSetup teamSetup = teamSetupQuery.execute(game.getActingTeam().getId(), setupName);
		if (teamSetup != null) {
			setupCoordinateService.removeIllegalCoordinates(teamSetup).applyTo(game);
			UtilBox.refreshBoxes(game);
		}
	}
}
