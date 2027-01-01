package com.fumbbl.ffb.client;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.CommonProperty;
import com.fumbbl.ffb.FactoryManager;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.IClientPropertyValue;
import com.fumbbl.ffb.client.handler.ClientCommandHandler;
import com.fumbbl.ffb.client.handler.ClientCommandHandlerMode;
import com.fumbbl.ffb.client.state.logic.ReplayLogicModule;
import com.fumbbl.ffb.client.ui.LogComponent;
import com.fumbbl.ffb.client.util.UiDispatcher;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.marking.FieldMarker;
import com.fumbbl.ffb.marking.PlayerMarker;
import com.fumbbl.ffb.marking.TransientPlayerMarker;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.net.NetCommandId;
import com.fumbbl.ffb.net.commands.ServerCommand;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.net.commands.ServerCommandReplayStatus;
import com.fumbbl.ffb.replay.DoOverPositionService;
import com.fumbbl.ffb.replay.ReplayStateReconstructionService;
import com.fumbbl.ffb.report.ReportId;
import com.fumbbl.ffb.util.ArrayTool;

import javax.swing.Timer;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author Kalimar
 */
public class ClientReplayer implements ActionListener {

	private static final int[] _TIMER_SETTINGS = {800, 400, 200, 100, 50, 25, 10};

	private final FantasyFootballClient fClient;
	private final List<ServerCommand> fReplayList;
	private final List<ServerCommand> fUnseenList;
	private final List<Integer> markingAffectingCommands;
	private final Map<Integer, Map<String, String>> markings;
	private int fLastReplayPosition, fReplaySpeed, fUnseenPosition, activeMarkingCommand = Integer.MIN_VALUE, fFirstCommandNr;
	private boolean fReplayDirectionForward, fStopping, fSkipping, control, online;
	private ClientCommandHandlerMode lastMode;
	private final Timer fTimer;
	private final UiDispatcher uiDispatcher = new UiDispatcher();
	private final ReplayStateReconstructionService reconstructionService = new ReplayStateReconstructionService();
	private final DoOverPositionService doOverPositionService = new DoOverPositionService();

	public ClientReplayer(FantasyFootballClient pClient) {
		fClient = pClient;
		fReplayList = new ArrayList<>();
		fUnseenList = new ArrayList<>();
		markingAffectingCommands = new ArrayList<>();
		markings = new HashMap<>();
		fLastReplayPosition = -1;
		fReplaySpeed = 1;
		fTimer = new Timer(1000, this);
		fTimer.setInitialDelay(0);
	}

	public ReplayControl getReplayControl() {
		return getClient().getUserInterface().getChat().getReplayControl();
	}

	public boolean isReplaying() {
		if (getClient().getUserInterface() == null) {
			return false;
		}
		return getClient().getUserInterface().getChat().isReplayShown();
	}

	public boolean isReplayingSingleSpeedForward() {
		return (isReplaying() && isReplayDirectionForward() && (getReplaySpeed() <= 1) && !fSkipping);
	}

	public FantasyFootballClient getClient() {
		return fClient;
	}

	public void add(ServerCommand pServerCommand) {
		if (pServerCommand != null) {
			if (isReplaying() || fStopping) {
				if (pServerCommand.isReplayable() || (pServerCommand.getId() == NetCommandId.SERVER_TALK)) {
					synchronized (fUnseenList) {
						fUnseenList.add(pServerCommand);
					}
				}
			} else {
				if (pServerCommand.isReplayable()) {
					synchronized (fReplayList) {
						fReplayList.add(pServerCommand);

						if ((pServerCommand.getCommandNr() > 0)
							&& ((fFirstCommandNr == 0) || (pServerCommand.getCommandNr() < fFirstCommandNr))) {
							fFirstCommandNr = pServerCommand.getCommandNr();
						}
					}
				}
			}
		}
	}

	public void init(ServerCommand[] pServerCommands, Set<Integer> markingAffectingCommands, IProgressListener pProgressListener) {
		markingAffectingCommands.addAll(this.markingAffectingCommands);
		this.markingAffectingCommands.clear();
		this.markingAffectingCommands.addAll(markingAffectingCommands);
		Collections.sort(this.markingAffectingCommands);
		markings.clear();

		List<ServerCommand> oldReplayList = new ArrayList<>(fReplayList);
		fReplayList.clear();
		Collections.addAll(fReplayList, pServerCommands);
		fReplayList.addAll(oldReplayList);
		getClient().getUserInterface().getLog().detachLogDocument();
		if (pProgressListener != null) {
			pProgressListener.initProgress(0, getReplaySize() - 1);
		}
		fLastReplayPosition = 0;
		fReplayDirectionForward = true;
		replayTo(getReplaySize(), ClientCommandHandlerMode.INITIALIZING, pProgressListener);
		getClient().getUserInterface().getLog().attachLogDocument();
	}

	private void setReplaySpeed(int pReplaySpeed) {
		fReplaySpeed = pReplaySpeed;
		fTimer.setDelay(_TIMER_SETTINGS[fReplaySpeed]);
		fTimer.setInitialDelay(_TIMER_SETTINGS[fReplaySpeed]);
	}

	public int getReplaySpeed() {
		return fReplaySpeed;
	}

	public void increaseReplaySpeed() {
		if (control && fReplaySpeed < _TIMER_SETTINGS.length - 1) {
			setReplaySpeed(fReplaySpeed + 1);
		}
	}

	public void decreaseReplaySpeed() {
		if (control && fReplaySpeed > 0) {
			setReplaySpeed(fReplaySpeed - 1);
		}
	}

	public void play(boolean pDirectionForward) {
		if (control) {
			fReplayDirectionForward = pDirectionForward;
			setReplaySpeed(1);
			if (fLastReplayPosition < 0) {
				if (fReplayDirectionForward) {
					fLastReplayPosition = 0;
				} else {
					fLastReplayPosition = Math.max(getReplaySize(), 0);
				}
			}
			resume();
		}
	}

	public void skip(boolean pDirectionForward) {
		if (control) {
			boolean oldReplayDirectionForward = fReplayDirectionForward;
			boolean running = fTimer.isRunning();
			if (running) {
				pause();
			}
			int position;
			if (pDirectionForward) {
				position = getReplaySize() - 1;
				for (int i = fLastReplayPosition + 1; i < getReplaySize(); i++) {
					if (isRegularEndTurnCommand(getReplayCommand(i))) {
						position = i;
						break;
					}
				}
			} else {
				position = 0;
				for (int i = fLastReplayPosition - 1; i > 0; i--) {
					if (isRegularEndTurnCommand(getReplayCommand(i))) {
						position = i;
						break;
					}
				}
			}
			fReplayDirectionForward = pDirectionForward;
			fSkipping = true;
			replayTo(position, ClientCommandHandlerMode.REPLAYING, null);
			fSkipping = false;
			fReplayDirectionForward = oldReplayDirectionForward;
			if (running) {
				resume();
			}
		}
	}

	private boolean isRegularEndTurnCommand(ServerCommand pServerCommand) {
		if ((NetCommandId.SERVER_MODEL_SYNC == pServerCommand.getId())
			&& (((ServerCommandModelSync) pServerCommand).getReportList().hasReport(ReportId.TURN_END))) {
			return getClient().getUserInterface().getLog().hasCommandHighlight(pServerCommand.getCommandNr());
		}
		return false;
	}

	public boolean isRunning() {
		return fTimer.isRunning();
	}

	public void actionPerformed(ActionEvent pE) {
		if (fStopping) {
			if (fUnseenPosition < getUnseenSize()) {
				ServerCommand unseenCommand;
				synchronized (fUnseenList) {
					unseenCommand = fUnseenList.get(fUnseenPosition);
				}
				if (unseenCommand != null) {
					if (unseenCommand.getId() == NetCommandId.SERVER_TALK) {
						ClientCommandHandler commandHandler = getClient().getCommandHandlerFactory()
							.getCommandHandler(NetCommandId.SERVER_TALK);
						commandHandler.handleNetCommand(unseenCommand, ClientCommandHandlerMode.INITIALIZING);
					} else {
						synchronized (fReplayList) {
							fReplayList.add(unseenCommand);
						}
						fLastReplayPosition = getReplaySize() - 1;
						replayTo(fLastReplayPosition + 1, ClientCommandHandlerMode.INITIALIZING, null);
					}
				}
				fUnseenPosition++;
			} else {
				fStopping = false;
				fTimer.stop();
				fUnseenList.clear();
				getClient().getUserInterface().getLog().getLogScrollPane().setScrollBarToMaximum();
			}
		} else if (fReplayDirectionForward) {
			if (fLastReplayPosition < getReplaySize()) {
				replayTo(fLastReplayPosition + 1, ClientCommandHandlerMode.REPLAYING, null);
			} else {
				pause();
				getReplayControl().showPause();
			}
		} else {
			if (fLastReplayPosition > 0) {
				replayTo(fLastReplayPosition - 1, ClientCommandHandlerMode.REPLAYING, null);
			} else {
				pause();
				getReplayControl().showPause();
			}
		}
	}

	private int getReplaySize() {
		synchronized (fReplayList) {
			return fReplayList.size();
		}
	}

	private int getUnseenSize() {
		synchronized (fUnseenList) {
			return fUnseenList.size();
		}
	}

	public ServerCommand getReplayCommand(int pPosition) {
		synchronized (fReplayList) {
			return fReplayList.get(pPosition);
		}
	}

	public void pause() {
		if (control && isRunning()) {
			fTimer.stop();
			sendReplayStatus();
		}
	}

	public void resume() {
		if (control && !isRunning()) {
			fTimer.start();
		}
	}

	private void replayTo(int pReplayPosition, ClientCommandHandlerMode pMode, IProgressListener pProgressListener) {
		sendReplayStatus(pReplayPosition);
		lastMode = pMode;
		int start = 0;
		if ((fLastReplayPosition >= 0) && (fLastReplayPosition < pReplayPosition)) {
			start = fLastReplayPosition;
		}
		if (start == 0) {
			activeMarkingCommand = Integer.MIN_VALUE;
			Game oldGame = getClient().getGame();
			FieldMarker[] oldFieldMarker = null;
			TransientPlayerMarker[] oldPlayerMarker = null;
			if (oldGame != null) {
				oldFieldMarker = oldGame.getFieldModel().getTransientFieldMarkers();
				oldPlayerMarker = oldGame.getFieldModel().getTransientPlayerMarkers();
			}
			Game game = reconstructionService.createBaseline(getClient().getGame(), getClient().getFactorySource(),
				getClient().getFactoryManager());
			getClient().setGame(game);

			if (ArrayTool.isProvided(oldFieldMarker)) {
				Arrays.stream(oldFieldMarker).forEach(marker -> game.getFieldModel().addTransient(marker));
			}

			if (ArrayTool.isProvided(oldPlayerMarker)) {
				Arrays.stream(oldPlayerMarker).forEach(marker -> {
					game.getFieldModel().addTransient(marker);
					getClient().getUserInterface().getFieldComponent().getLayerPlayers().updatePlayerMarker(marker);
				});
			}
			getClient().getUserInterface().init(game.getOptions());

		}
		ServerCommand serverCommand = null;
		IFactorySource applicationSource = getClient().getGame().getApplicationSource().forContext(FactoryType.FactoryContext.APPLICATION);
		FactoryManager factoryManager = getClient().getGame().getApplicationSource().getFactoryManager();
		List<Game> gameVersions = new ArrayList<>();
		boolean automarkingEnabled = ClientMode.REPLAY == getClient().getMode() && IClientPropertyValue.AUTO_MARKING.contains(getClient().getProperty(CommonProperty.SETTING_PLAYER_MARKING_TYPE));
		if (pMode == ClientCommandHandlerMode.INITIALIZING && automarkingEnabled) {
			gameVersions.add(cloneGame(applicationSource, factoryManager));
			getClient().getCommunication().sendLoadPlayerMarkings(0, gameVersions.get(0), getClient().getParameters().getCoach());

		}
		for (int i = start; i < pReplayPosition; i++) {
			serverCommand = getReplayCommand(i);
			if (serverCommand != null) {
				// System.out.println(serverCommand.toXml(0));
				getClient().getCommandHandlerFactory().handleNetCommand(serverCommand, pMode);
				reconstructionService.resetInducementsOnCoinChoice(getClient().getGame(), serverCommand);
				if (pMode == ClientCommandHandlerMode.INITIALIZING) {
					if (automarkingEnabled && markingAffectingCommands.contains(serverCommand.getCommandNr())) {
						gameVersions.add(cloneGame(applicationSource, factoryManager));
						int index = gameVersions.size() - 1;
						getClient().getCommunication().sendLoadPlayerMarkings(index, gameVersions.get(index), getClient().getParameters().getCoach());
					}
				} else if (!markings.isEmpty()) {
					applyMarkings(serverCommand.getCommandNr());
				}
			}
			if (pProgressListener != null) {
				pProgressListener.updateProgress((i - start));
			}
		}
		fLastReplayPosition = pReplayPosition;
		if ((serverCommand != null) && (pMode == ClientCommandHandlerMode.REPLAYING)) {
			highlightCommand(serverCommand.getCommandNr());
		}
		refreshUserInterface();
	}

	private Game cloneGame(IFactorySource applicationSource, FactoryManager factoryManager) {
		Game game = new Game(applicationSource, factoryManager);
		game.initFrom(applicationSource, getClient().getGame().toJsonValue());
		return game;
	}

	public void replayToCommand(int pCommandNr) {
		pause();
		getClient().getUserInterface().getChat().getReplayControl().showPause();
		int position = findPositionForCommand(pCommandNr);
		if (position >= 0) {
			fLastReplayPosition = 0;
			fReplayDirectionForward = true;
			fSkipping = true;
			replayTo(position + 1, ClientCommandHandlerMode.REPLAYING, null);
			fSkipping = false;
		}
	}

	private int findPositionForCommand(int pCommandNr) {
		int position = -1;
		for (int i = 0; i < getReplaySize(); i++) {
			ServerCommand serverCommand = getReplayCommand(i);
			if (serverCommand.getCommandNr() == pCommandNr) {
				position = i;
				break;
			}
		}
		return position;
	}

	private void highlightCommand(int pCommandNr) {
		LogComponent log = getClient().getUserInterface().getLog();
		boolean commandShown = log.highlightCommand(pCommandNr, fReplayDirectionForward);
		if (!commandShown) {
			int commandNr = pCommandNr;
			if (fReplayDirectionForward) {
				int lastCommand = getReplayCommand(getReplaySize() - 1).getCommandNr();
				while (!commandShown && (commandNr <= lastCommand)) {
					commandShown = log.highlightCommand(++commandNr, fReplayDirectionForward);
				}

			} else {
				while (!commandShown && (commandNr > log.getMinimumCommandNr())) {
					commandShown = log.highlightCommand(--commandNr, fReplayDirectionForward);
				}
			}
		}
	}

	private void refreshUserInterface() {
		UserInterface userInterface = getClient().getUserInterface();
		userInterface.refresh();
		getClient().updateClientState();
		userInterface.getDialogManager().updateDialog();
	}

	public boolean isReplayDirectionForward() {
		return fReplayDirectionForward;
	}

	public void start() {
		setReplaySpeed(0);
		getClient().getUserInterface().getChat().showReplay(true);
		getClient().getUserInterface().getLog().enableReplay(true);
		getReplayControl().showPause();
		getReplayControl().setActive(false);
	}

	public void positionOnFirstCommand() {
		LogComponent log = getClient().getUserInterface().getLog();
		replayToCommand(log.findCommandNr(1));
		uiDispatcher.runOnUiThreadAndWait(() -> getClient().getUserInterface().getLog().getLogScrollPane().setScrollBarToMinimum());
	}

	public void positionOnLastCommand() {
		fReplayDirectionForward = false;
		fLastReplayPosition = Math.max(getReplaySize() - 1, 0);
		ServerCommand serverCommand = getReplayCommand(fLastReplayPosition);
		if (serverCommand != null) {
			highlightCommand(serverCommand.getCommandNr());
		}
		uiDispatcher.runOnUiThreadAndWait(() -> getClient().getUserInterface().getLog().getLogScrollPane().setScrollBarToMaximum());
	}

	public void stop() {
		if (control) {
			pause();
			replayTo(getReplaySize(), ClientCommandHandlerMode.REPLAYING, null);
			fUnseenPosition = 0;
			fStopping = true;
			setReplaySpeed(4);
			getClient().getUserInterface().getLog().hideHighlight();
			getClient().getUserInterface().getLog().enableReplay(false);
			getClient().getUserInterface().getChat().showReplay(false);
			fTimer.start();
		}
	}

	public int getFirstCommandNr() {
		return fFirstCommandNr;
	}

	public boolean addMarkingConfigs(int index, Map<String, String> markings) {
		this.markings.put(markingAffectingCommands.get(index), markings);
		if (markingAffectingCommands.size() == this.markings.size()) {
			applyMarkings(fLastReplayPosition);
			return true;
		}
		return false;
	}

	private synchronized void applyMarkings(int commandNr) {
		int relevantCommand = findMarkingAffectingCommand(commandNr);

		if (relevantCommand != activeMarkingCommand) {
			activeMarkingCommand = relevantCommand;
			Map<String, String> currentMarkings = markings.get(activeMarkingCommand);
			if (currentMarkings != null) {
				Game game = getClient().getGame();
				for (Player<?> player : game.getPlayers()) {
					PlayerMarker playerMarker = game.getFieldModel().getPlayerMarker(player.getId());
					if (playerMarker == null) {
						playerMarker = new PlayerMarker(player.getId());
					}
					playerMarker.setHomeText(currentMarkings.get(player.getId()));
					getClient().getGame().getFieldModel().add(playerMarker);
					//getClient().getUserInterface().getFieldComponent().getLayerPlayers().updatePlayerMarker(playerMarker);
				}
			}
		}
	}

	private int findMarkingAffectingCommand(int commandNr) {
		int relevantCommand = 0;
		for (int mac : this.markingAffectingCommands) {
			if (mac < commandNr) {
				relevantCommand = mac;
			} else {
				break;
			}
		}
		return relevantCommand;
	}

	private void sendReplayStatus() {
		sendReplayStatus(fLastReplayPosition);
	}

	private void sendReplayStatus(int pReplayPosition) {
		if (control && online && lastMode == ClientCommandHandlerMode.REPLAYING) {
			fClient.getCommunication().sendReplayState(pReplayPosition, fReplaySpeed, isRunning(), fReplayDirectionForward, fSkipping);
		}
	}

	// must not be synchronized, the body is handed over to the event dispatch thread which also needs this monitor
	public void handleCommand(ServerCommandReplayStatus command, ReplayLogicModule.ReplayCallbacks callbacks) {
		uiDispatcher.runOnUiThreadWithoutWaiting(() -> {
			fTimer.stop();
			setReplaySpeed(command.getSpeed());
			if (fLastReplayPosition != command.getCommandNr()) {
				fSkipping = true;
				fReplayDirectionForward = fLastReplayPosition < command.getCommandNr();
				replayTo(command.getCommandNr(), ClientCommandHandlerMode.REPLAYING, null);
				fSkipping = false;
			}
			fReplayDirectionForward = command.isForward();
			if (command.isRunning()) {
				fTimer.start();
			} else {
				fTimer.stop();
			}
			callbacks.playStatus(command.isRunning(), command.isForward());
		});

	}

	public void setControl(boolean control) {
		this.control = control;
	}

	public boolean hasControl() {
		return control;
	}

	public void setOnline(boolean online) {
		this.online = online;
	}

	public boolean isOnline() {
		return online;
	}

	/**
	 * Pauses the replay and moves it back to the last position a game can be continued from, unless it already is at such
	 * a position.
	 *
	 * @return the position or {@link DoOverPositionService#NO_POSITION} if there is none, the replay is not moved then
	 */
	public int moveToDoOverPosition() {
		pause();
		getReplayControl().showPause();
		List<ServerCommand> commands;
		synchronized (fReplayList) {
			commands = new ArrayList<>(fReplayList);
		}
		int position = doOverPositionService.findPosition(commands, Math.max(fLastReplayPosition, 0));
		if (position != DoOverPositionService.NO_POSITION && position != fLastReplayPosition) {
			boolean oldReplayDirectionForward = fReplayDirectionForward;
			fReplayDirectionForward = position > fLastReplayPosition;
			fSkipping = true;
			replayTo(position, ClientCommandHandlerMode.REPLAYING, null);
			fSkipping = false;
			fReplayDirectionForward = oldReplayDirectionForward;
		}
		return position;
	}

	/**
	 * Forgets the current replay, so the client can take part in a game afterwards. Has to be called on the event dispatch
	 * thread.
	 */
	public void terminate() {
		fTimer.stop();
		fStopping = false;
		fSkipping = false;
		control = false;
		online = false;
		lastMode = null;
		synchronized (fReplayList) {
			fReplayList.clear();
			fFirstCommandNr = 0;
		}
		synchronized (fUnseenList) {
			fUnseenList.clear();
			fUnseenPosition = 0;
		}
		fLastReplayPosition = -1;
		fReplayDirectionForward = true;
		setReplaySpeed(1);
		markingAffectingCommands.clear();
		markings.clear();
		activeMarkingCommand = Integer.MIN_VALUE;

		LogComponent log = getClient().getUserInterface().getLog();
		log.hideHighlight();
		log.enableReplay(false);
		// the log contains the complete original game
		log.detachLogDocument();
		log.attachLogDocument();
		getReplayControl().showPause();
		getClient().getUserInterface().getChat().showReplay(false);
	}
}
