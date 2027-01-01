package com.fumbbl.ffb.server.util;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.CommonProperty;
import com.fumbbl.ffb.CommonPropertyValue;
import com.fumbbl.ffb.marking.SortMode;
import com.fumbbl.ffb.net.ServerStatus;
import com.fumbbl.ffb.net.commands.ClientCommandDoOver;
import com.fumbbl.ffb.net.commands.ServerCommandDoOver;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.IServerLogLevel;
import com.fumbbl.ffb.server.ReplayState;
import com.fumbbl.ffb.server.db.DbStatementId;
import com.fumbbl.ffb.server.db.query.DbUserSettingsQuery;
import com.fumbbl.ffb.server.net.ReplaySessionManager;
import com.fumbbl.ffb.server.net.SessionManager;
import com.fumbbl.ffb.util.StringTool;
import org.eclipse.jetty.websocket.api.Session;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Turns a shared replay into a test game played by two of the connected coaches, all others become spectators.
 */
public class DoOverService {

	private final FantasyFootballServer server;
	private final DoOverGameFactory gameFactory;

	public DoOverService(FantasyFootballServer server) {
		this(server, new DoOverGameFactory(server));
	}

	DoOverService(FantasyFootballServer server, DoOverGameFactory gameFactory) {
		this.server = server;
		this.gameFactory = gameFactory;
	}

	/**
	 * @return id of the game shown in the replay of the session, 0 if there is none
	 */
	public long replayedGameId(Session session) {
		ReplayState replayState = replayState(session);
		return replayState == null ? 0 : replayState.getGameId();
	}

	/**
	 * Checks if the session controls a shared replay and if both selected coaches take part in it.
	 */
	public boolean isValid(ClientCommandDoOver request, Session session) {
		ReplaySessionManager replaySessionManager = server.getReplaySessionManager();
		if (!replaySessionManager.hasControl(session) || replayedGameId(session) <= 0 || server.isBlockingNewGames()
			|| !StringTool.isProvided(request.getHomeCoach()) || !StringTool.isProvided(request.getAwayCoach())
			|| request.getHomeCoach().equalsIgnoreCase(request.getAwayCoach())) {
			return false;
		}
		String replayName = replaySessionManager.replayNameForSession(session);
		return replaySessionManager.sessionOfCoach(replayName, request.getHomeCoach()) != null
			&& replaySessionManager.sessionOfCoach(replayName, request.getAwayCoach()) != null;
	}

	/**
	 * Creates the game, terminates the replay and moves all its sessions to the game. If the game can not be created the
	 * replay is not affected and only the given session is informed.
	 */
	public void convert(ClientCommandDoOver request, Session session, GameState replayedGame) {
		GameState gameState;
		try {
			gameState = gameFactory.create(replayedGame, request.getPosition(), request.getHomeCoach(),
				request.getAwayCoach());
		} catch (RuntimeException exception) {
			server.getDebugLog().log(replayedGame.getId(), exception);
			server.getCommunication().sendStatus(session, ServerStatus.DO_OVER_UNAVAILABLE, null);
			return;
		}

		String replayName = server.getReplaySessionManager().replayNameForSession(session);
		server.getDebugLog().logReplay(IServerLogLevel.WARN, replayName, null,
			"Replay is continued as game " + gameState.getId());

		List<Participant> participants = findParticipants(replayName, request);
		terminateReplay(replayName, participants, gameState.getId());
		startGame(gameState, participants);
	}

	private List<Participant> findParticipants(String replayName, ClientCommandDoOver request) {
		ReplaySessionManager replaySessionManager = server.getReplaySessionManager();
		Session homeSession = replaySessionManager.sessionOfCoach(replayName, request.getHomeCoach());
		Session awaySession = replaySessionManager.sessionOfCoach(replayName, request.getAwayCoach());

		List<Participant> participants = new ArrayList<>();
		// players join first, so spectators already receive the names of both coaches
		participants.add(participant(homeSession, ClientMode.PLAYER, true));
		participants.add(participant(awaySession, ClientMode.PLAYER, false));
		Arrays.stream(replaySessionManager.sessionsForReplay(replayName))
			.filter(session -> session != homeSession && session != awaySession)
			.forEach(session -> participants.add(participant(session, ClientMode.SPECTATOR, false)));
		return participants;
	}

	private Participant participant(Session session, ClientMode mode, boolean homeCoach) {
		ReplaySessionManager replaySessionManager = server.getReplaySessionManager();
		List<String> properties = replaySessionManager.isAuthenticated(session) ? Collections.emptyList()
			: Collections.singletonList(SessionManager.PROPERTY_UNVERIFIED);
		return new Participant(session, replaySessionManager.coach(session), mode, homeCoach, properties);
	}

	/**
	 * Removes everything that is related to the replay. The sessions are registered for the game before they are removed
	 * from the replay, so there is no point in time at which they do not belong to anything.
	 */
	private void terminateReplay(String replayName, List<Participant> participants, long gameId) {
		ReplaySessionManager replaySessionManager = server.getReplaySessionManager();
		for (Participant participant : participants) {
			server.getSessionManager().addSession(participant.session, gameId, participant.coach, participant.mode,
				participant.homeCoach, participant.properties);
			server.getSketchManager().remove(participant.session);
			replaySessionManager.removeSession(participant.session);
		}
		server.getReplayCache().closeReplay(replayName);

		for (Participant participant : participants) {
			ClientMode clientMode = participant.mode == ClientMode.PLAYER ? ClientMode.DO_OVER : ClientMode.SPECTATOR;
			server.getCommunication().send(participant.session, new ServerCommandDoOver(gameId, clientMode), true);
		}
	}

	private void startGame(GameState gameState, List<Participant> participants) {
		for (Participant participant : participants) {
			UtilServerStartGame.sendServerJoin(gameState, participant.session, participant.coach, participant.homeCoach,
				participant.mode, participant.properties);
		}
		UtilServerStartGame.startGame(gameState);
		participants.stream().filter(participant -> participant.mode == ClientMode.PLAYER)
			.forEach(participant -> loadAutomaticMarkings(gameState, participant));
		gameState.startNextStep();
	}

	/**
	 * Only automatic markings are loaded, manual ones are stored for the team and might belong to a different coach.
	 */
	private void loadAutomaticMarkings(GameState gameState, Participant participant) {
		DbUserSettingsQuery userSettingsQuery = (DbUserSettingsQuery) server.getDbQueryFactory()
			.getStatement(DbStatementId.USER_SETTINGS_QUERY);
		userSettingsQuery.execute(participant.coach);
		String markingType = userSettingsQuery.getSettingValue(CommonProperty.SETTING_PLAYER_MARKING_TYPE);
		SortMode sortMode;
		if (CommonPropertyValue.SETTING_PLAYER_MARKING_TYPE_AUTO.equalsIgnoreCase(markingType)) {
			sortMode = SortMode.DEFAULT;
		} else if (CommonPropertyValue.SETTING_PLAYER_MARKING_TYPE_AUTO_NO_SORT.equalsIgnoreCase(markingType)) {
			sortMode = SortMode.NONE;
		} else {
			return;
		}
		new MarkerLoadingService().loadMarker(gameState, participant.session, participant.homeCoach, true, sortMode);
	}

	private ReplayState replayState(Session session) {
		return server.getReplayCache().replayState(server.getReplaySessionManager().replayNameForSession(session));
	}

	private static class Participant {
		private final Session session;
		private final String coach;
		private final ClientMode mode;
		private final boolean homeCoach;
		private final List<String> properties;

		private Participant(Session session, String coach, ClientMode mode, boolean homeCoach, List<String> properties) {
			this.session = session;
			this.coach = coach;
			this.mode = mode;
			this.homeCoach = homeCoach;
			this.properties = properties;
		}
	}
}
