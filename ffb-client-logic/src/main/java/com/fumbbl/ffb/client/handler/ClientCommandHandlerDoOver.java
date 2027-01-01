package com.fumbbl.ffb.client.handler;

import com.fumbbl.ffb.client.ClientData;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.TextStyle;
import com.fumbbl.ffb.client.UserInterface;
import com.fumbbl.ffb.client.overlay.sketch.ClientSketchManager;
import com.fumbbl.ffb.client.state.ClientState;
import com.fumbbl.ffb.client.state.logic.LogicModule;
import com.fumbbl.ffb.client.state.logic.ReplayLogicModule;
import com.fumbbl.ffb.client.util.UiDispatcher;
import com.fumbbl.ffb.client.util.UtilClientCursor;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.net.NetCommandId;
import com.fumbbl.ffb.net.commands.ServerCommandDoOver;

import java.util.Arrays;

/**
 * Leaves the shared replay, the commands following this one belong to the game created from it.
 */
public class ClientCommandHandlerDoOver extends ClientCommandHandler {

	private final UiDispatcher uiDispatcher = new UiDispatcher();

	protected ClientCommandHandlerDoOver(FantasyFootballClient client) {
		super(client);
	}

	@Override
	public NetCommandId getId() {
		return NetCommandId.SERVER_DO_OVER;
	}

	@Override
	public boolean handleNetCommand(NetCommand netCommand, ClientCommandHandlerMode mode) {
		ServerCommandDoOver command = (ServerCommandDoOver) netCommand;
		// the replay timer runs on the event dispatch thread, so it can not interfere with leaving the replay there
		uiDispatcher.runOnUiThreadAndWait(() -> leaveReplay(command));
		return true;
	}

	private void leaveReplay(ServerCommandDoOver command) {
		ClientState<? extends LogicModule, ? extends FantasyFootballClient> clientState = getClient().getClientState();
		if (clientState != null && clientState.getLogicModule() instanceof ReplayLogicModule) {
			((ReplayLogicModule) clientState.getLogicModule()).replayTerminated();
		}

		UserInterface userInterface = getClient().getUserInterface();
		getClient().getReplayer().terminate();

		ClientSketchManager sketchManager = userInterface.getSketchManager();
		sketchManager.clearAll();
		sketchManager.preventedCoaches().forEach(sketchManager::allowSketching);
		sketchManager.hiddenCoaches().forEach(sketchManager::showSketches);
		getClient().setActiveOverlay(null);
		UtilClientCursor.setDefaultCursor(userInterface);

		ClientData clientData = getClient().getClientData();
		clientData.setCoachControllingReplay(null);

		discardReplayedGame();
		getClient().setMode(command.getClientMode());

		userInterface.getChat().append(TextStyle.SPECTATOR,
			command.getClientMode().isPlaying() ? "The replay is over, the game continues with you as coach"
				: "The replay is over, the game continues with you as spectator");
	}

	/**
	 * The replayed game is shown until the state of the new one arrives, but coaches must not be able to interact with it.
	 */
	private void discardReplayedGame() {
		Game game = getClient().getGame();
		game.setDialogParameter(null);
		game.setFinished(null);
		game.setHomePlaying(true);
		game.setWaitingForOpponent(true);
		// existing markers are usually kept when the new state arrives
		FieldModel fieldModel = game.getFieldModel();
		Arrays.stream(fieldModel.getFieldMarkers()).forEach(fieldModel::remove);
		Arrays.stream(fieldModel.getPlayerMarkers()).forEach(fieldModel::remove);
		Arrays.stream(fieldModel.getTransientFieldMarkers()).forEach(fieldModel::removeTransient);
		Arrays.stream(fieldModel.getTransientPlayerMarkers()).forEach(fieldModel::removeTransient);
	}
}
