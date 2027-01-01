package com.fumbbl.ffb.server.handler;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.CommonProperty;
import com.fumbbl.ffb.net.commands.ClientCommandUserSettings;
import com.fumbbl.ffb.server.DbUpdater;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameCache;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.net.SessionManager;
import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The names of coaches joining a replay are not always verified, so they must not change the settings of others.
 */
class ServerCommandHandlerUserSettingsTest {

	private static final long GAME_ID = 1;

	private final Session session = mock(Session.class);
	private final SessionManager sessionManager = new SessionManager();
	private final DbUpdater dbUpdater = mock(DbUpdater.class);
	private final GameState gameState = mock(GameState.class);
	private final FantasyFootballServer server = mock(FantasyFootballServer.class);

	@BeforeEach
	void setUp() {
		GameCache gameCache = mock(GameCache.class);
		when(gameCache.getGameStateById(GAME_ID)).thenReturn(gameState);
		when(server.getGameCache()).thenReturn(gameCache);
		when(server.getSessionManager()).thenReturn(sessionManager);
		when(server.getDbUpdater()).thenReturn(dbUpdater);
	}

	@Test
	void settingsOfVerifiedCoachesAreStored() {
		sendSettings(Collections.emptyList());

		verify(dbUpdater).add(any());
		verify(gameState).setGameplaySettings(eq(true), anyMap());
	}

	@Test
	void settingsOfUnverifiedCoachesOnlyApplyToTheGame() {
		sendSettings(Collections.singletonList(SessionManager.PROPERTY_UNVERIFIED));

		verify(dbUpdater, never()).add(any());
		verify(gameState).setGameplaySettings(eq(true), anyMap());
	}

	private void sendSettings(List<String> properties) {
		sessionManager.addSession(session, GAME_ID, "coach", ClientMode.PLAYER, true, properties);
		ClientCommandUserSettings command = new ClientCommandUserSettings();
		command.addSetting(CommonProperty.SETTING_SOUND_VOLUME, "50");
		new ServerCommandHandlerUserSettings(server).handleCommand(new ReceivedCommand(command, session));
	}
}
