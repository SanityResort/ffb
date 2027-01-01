package com.fumbbl.ffb.server.util;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.ServerCommunication;
import com.fumbbl.ffb.server.net.SessionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Coaches of Do Over games do not need to own the teams, so they must not access the setups stored for them.
 */
class UtilServerSetupTest {

	private final FantasyFootballServer server = mock(FantasyFootballServer.class);
	private final GameState gameState = mock(GameState.class);

	@BeforeEach
	void setUp() {
		when(server.getCommunication()).thenReturn(mock(ServerCommunication.class));
		when(server.getSessionManager()).thenReturn(new SessionManager());
		when(gameState.getServer()).thenReturn(server);
		when(gameState.isDoOver()).thenReturn(true);
		when(gameState.getGame()).thenReturn(mock(Game.class));
	}

	@Test
	void doOverGamesDoNotAccessStoredSetups() {
		UtilServerSetup.loadTeamSetup(gameState, null);
		UtilServerSetup.loadTeamSetup(gameState, "setup");
		UtilServerSetup.saveTeamSetup(gameState, "setup", new int[]{1}, new FieldCoordinate[]{new FieldCoordinate(1, 1)});
		UtilServerSetup.deleteTeamSetup(gameState, "setup");

		verify(server, never()).getDbQueryFactory();
		verify(server, never()).getDbUpdateFactory();
		verify(server, never()).getDbUpdater();
	}
}
