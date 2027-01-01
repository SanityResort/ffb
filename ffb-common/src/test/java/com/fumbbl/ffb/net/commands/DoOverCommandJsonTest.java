package com.fumbbl.ffb.net.commands;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.FactoryType.Factory;
import com.fumbbl.ffb.factory.ClientModeFactory;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.factory.application.NetCommandIdFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DoOverCommandJsonTest {

	private IFactorySource source;

	@BeforeEach
	void setUp() {
		source = mock(IFactorySource.class);
		when(source.forContext(any())).thenReturn(source);
		when(source.<NetCommandIdFactory>getFactory(Factory.NET_COMMAND_ID)).thenReturn(new NetCommandIdFactory());
		when(source.<ClientModeFactory>getFactory(Factory.CLIENT_MODE)).thenReturn(new ClientModeFactory());
	}

	@Test
	void requestKeepsPositionAndCoaches() {
		ClientCommandDoOver restored =
			new ClientCommandDoOver().initFrom(source, new ClientCommandDoOver(42, "homeCoach", "awayCoach").toJsonValue());

		assertEquals(42, restored.getPosition());
		assertEquals("homeCoach", restored.getHomeCoach());
		assertEquals("awayCoach", restored.getAwayCoach());
	}

	@Test
	void notificationKeepsGameAndMode() {
		ServerCommandDoOver restored =
			new ServerCommandDoOver().initFrom(source, new ServerCommandDoOver(1234567890123L, ClientMode.DO_OVER).toJsonValue());

		assertEquals(1234567890123L, restored.getGameId());
		assertEquals(ClientMode.DO_OVER, restored.getClientMode());
		assertFalse(restored.isReplayable());
	}

	@Test
	void onlyPlayersAndDoOverCoachesArePlaying() {
		assertTrue(ClientMode.PLAYER.isPlaying());
		assertTrue(ClientMode.DO_OVER.isPlaying());
		assertFalse(ClientMode.SPECTATOR.isPlaying());
		assertFalse(ClientMode.REPLAY.isPlaying());
	}
}
