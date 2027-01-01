package com.fumbbl.ffb.client.handler;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.FactoryManager;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.client.ClientData;
import com.fumbbl.ffb.client.ClientReplayer;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.FieldComponent;
import com.fumbbl.ffb.client.UserInterface;
import com.fumbbl.ffb.client.overlay.sketch.ClientSketchManager;
import com.fumbbl.ffb.client.state.ClientState;
import com.fumbbl.ffb.client.state.logic.ReplayLogicModule;
import com.fumbbl.ffb.client.ui.ChatComponent;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.marking.FieldMarker;
import com.fumbbl.ffb.marking.PlayerMarker;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.net.commands.ServerCommandDoOver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClientCommandHandlerDoOverTest {

	private final FantasyFootballClient client = mock(FantasyFootballClient.class);
	private final ClientReplayer replayer = mock(ClientReplayer.class);
	private final ReplayLogicModule logicModule = mock(ReplayLogicModule.class);
	private final ClientSketchManager sketchManager = mock(ClientSketchManager.class);
	private final ClientData clientData = new ClientData();
	private Game game;

	@BeforeEach
	void setUp() {
		IFactorySource source = mock(IFactorySource.class);
		game = new Game(source, mock(FactoryManager.class));
		ClientState<?, ?> clientState = mock(ClientState.class);
		doReturn(logicModule).when(clientState).getLogicModule();
		doReturn(clientState).when(client).getClientState();
		UserInterface userInterface = mock(UserInterface.class);
		when(userInterface.getChat()).thenReturn(mock(ChatComponent.class));
		when(userInterface.getFieldComponent()).thenReturn(mock(FieldComponent.class));
		when(userInterface.getSketchManager()).thenReturn(sketchManager);
		when(client.getUserInterface()).thenReturn(userInterface);
		when(client.getReplayer()).thenReturn(replayer);
		when(client.getClientData()).thenReturn(clientData);
		when(client.getGame()).thenReturn(game);
	}

	@Test
	void replayIsTerminatedForCoaches() {
		clientData.setCoachControllingReplay("controlling");

		leaveReplay(ClientMode.DO_OVER);

		verify(logicModule).replayTerminated();
		verify(replayer).terminate();
		verify(sketchManager).clearAll();
		verify(client).setActiveOverlay(null);
		verify(client).setMode(ClientMode.DO_OVER);
		assertNull(clientData.getCoachControllingReplay());
	}

	@Test
	void spectatorsLeaveTheReplayAsWell() {
		leaveReplay(ClientMode.SPECTATOR);

		verify(replayer).terminate();
		verify(client).setMode(ClientMode.SPECTATOR);
	}

	@Test
	void replayedGameIsBlockedAndItsMarkersAreNotKept() {
		game.getFieldModel().add(new FieldMarker(new FieldCoordinate(1, 1), "home", null));
		game.getFieldModel().add(new PlayerMarker("player"));

		leaveReplay(ClientMode.DO_OVER);

		assertTrue(game.isWaitingForOpponent());
		assertEquals(0, game.getFieldModel().getFieldMarkers().length);
		assertEquals(0, game.getFieldModel().getPlayerMarkers().length);
	}

	private void leaveReplay(ClientMode mode) {
		new ClientCommandHandlerDoOver(client)
			.handleNetCommand(new ServerCommandDoOver(99, mode), ClientCommandHandlerMode.QUEUING);
	}
}
