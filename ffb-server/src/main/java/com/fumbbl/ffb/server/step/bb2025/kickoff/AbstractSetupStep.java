package com.fumbbl.ffb.server.step.bb2025.kickoff;

import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.net.commands.ClientCommandEndTurn;
import com.fumbbl.ffb.net.commands.ClientCommandSetupPlayer;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.step.AbstractStep;
import com.fumbbl.ffb.server.step.StepCommandStatus;
import com.fumbbl.ffb.server.util.bb2025.OfferedPlayerChoiceService;
import com.fumbbl.ffb.server.util.bb2025.SetupCommandService;
import com.fumbbl.ffb.server.util.bb2025.SetupCoordinateService;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Base class for steps in which a coach places players, either during setup or because of a kickoff event or inducement.
 */
public abstract class AbstractSetupStep extends AbstractStep {

	protected final SetupCommandService setupCommandService = new SetupCommandService();
	protected final OfferedPlayerChoiceService offeredPlayerChoiceService = new OfferedPlayerChoiceService();
	private final SetupCoordinateService setupCoordinateService = new SetupCoordinateService();

	protected AbstractSetupStep(GameState gameState) {
		super(gameState);
	}

	/**
	 * Places the player if this is legal during setup.
	 *
	 * @param selectable whether the coach may currently move the player
	 */
	protected StepCommandStatus setupPlayer(ReceivedCommand receivedCommand, Predicate<Player<?>> selectable) {
		Optional<String> rejection =
			setupCommandService.findSetupRejection(getGameState(), receivedCommand, selectable);
		if (rejection.isPresent()) {
			return rejectSetupPlayer(receivedCommand, rejection.get());
		}
		setupCommandService.placePlayer(getGameState().getGame(), (ClientCommandSetupPlayer) receivedCommand.getCommand());
		return StepCommandStatus.SKIP_STEP;
	}

	/**
	 * Ignores the command and resets the position of the player in the client.
	 */
	protected StepCommandStatus rejectSetupPlayer(ReceivedCommand receivedCommand, String reason) {
		reject(receivedCommand, reason);
		setupCommandService.resendPositions(getGameState(), receivedCommand);
		return StepCommandStatus.UNHANDLED_COMMAND;
	}

	/**
	 * Applies the coordinates that are part of the end turn command, those that are not legal are ignored.
	 *
	 * @param selectable whether the coach may currently move the player
	 */
	protected void applyPlayerCoordinates(ReceivedCommand receivedCommand, Predicate<Player<?>> selectable) {
		ClientCommandEndTurn endTurnCommand = (ClientCommandEndTurn) receivedCommand.getCommand();
		if (!setupCoordinateService.applyCoordinates(getGameState().getGame(), endTurnCommand.getPlayerCoordinates(),
			selectable)) {
			reject(receivedCommand, "ignored coordinates of players that can not be set up there, the setup still ends");
		}
	}
}
