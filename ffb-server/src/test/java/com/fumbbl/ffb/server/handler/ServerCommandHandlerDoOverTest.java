package com.fumbbl.ffb.server.handler;

import com.fumbbl.ffb.net.ServerStatus;
import com.fumbbl.ffb.net.commands.ClientCommandDoOver;
import com.fumbbl.ffb.server.DebugLog;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameCache;
import com.fumbbl.ffb.server.ReplayCache;
import com.fumbbl.ffb.server.ReplayState;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.net.ReplaySessionManager;
import com.fumbbl.ffb.server.net.ServerCommunication;
import com.fumbbl.ffb.server.net.commands.InternalServerCommandDoOverLoaded;
import com.fumbbl.ffb.server.request.ServerRequestLoadDoOver;
import com.fumbbl.ffb.server.request.ServerRequestProcessor;
import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ServerCommandHandlerDoOverTest {

	private static final String REPLAY = "replay";

	private final Session controlling = mock(Session.class);
	private final Session other = mock(Session.class);
	private final FantasyFootballServer server = mock(FantasyFootballServer.class);
	private final ServerCommunication communication = mock(ServerCommunication.class);
	private final ServerRequestProcessor requestProcessor = mock(ServerRequestProcessor.class);

	@BeforeEach
	void setUp() {
		ReplaySessionManager sessionManager = new ReplaySessionManager();
		sessionManager.addSession(controlling, REPLAY, "controlling");
		sessionManager.addSession(other, REPLAY, "other");
		ReplayCache replayCache = mock(ReplayCache.class);
		when(replayCache.replayState(REPLAY)).thenReturn(new ReplayState(REPLAY, 1));
		when(server.getReplaySessionManager()).thenReturn(sessionManager);
		when(server.getReplayCache()).thenReturn(replayCache);
		when(server.getCommunication()).thenReturn(communication);
		when(server.getRequestProcessor()).thenReturn(requestProcessor);
		when(server.getGameCache()).thenReturn(mock(GameCache.class));
		when(server.getDebugLog()).thenReturn(mock(DebugLog.class));
	}

	@Test
	void requestsOfOtherCoachesAreIgnored() {
		request(other, "other");

		verifyNoInteractions(communication, requestProcessor);
	}

	@Test
	void coachesHaveToBeConnected() {
		request(controlling, "missing");

		verify(communication).sendStatus(controlling, ServerStatus.DO_OVER_UNAVAILABLE, null);
		verify(requestProcessor, never()).add(any());
	}

	@Test
	void gamesThatAreNotStoredAnymoreAreRequestedFromTheBackup() {
		request(controlling, "other");

		verify(requestProcessor).add(any(ServerRequestLoadDoOver.class));
		verifyNoInteractions(communication);
	}

	@Test
	void controllingCoachIsInformedIfTheBackupHasNoGame() {
		ClientCommandDoOver request = new ClientCommandDoOver(1, "controlling", "other");

		new ServerCommandHandlerDoOverLoaded(server)
			.handleCommand(new ReceivedCommand(new InternalServerCommandDoOverLoaded(request, null), controlling));

		verify(communication).sendStatus(controlling, ServerStatus.DO_OVER_UNAVAILABLE, null);
	}

	private void request(Session session, String awayCoach) {
		new ServerCommandHandlerDoOver(server)
			.handleCommand(new ReceivedCommand(new ClientCommandDoOver(1, "controlling", awayCoach), session));
	}
}
