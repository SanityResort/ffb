package com.fumbbl.ffb.client.state.logic;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.net.ClientCommunication;
import com.fumbbl.ffb.net.ServerStatus;
import com.fumbbl.ffb.net.commands.ServerCommandStatus;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ReplayLogicModuleTest {

	@Test
	void rejectedDoOverKeepsTheReplayOpen() {
		ClientCommunication communication = mock(ClientCommunication.class);
		FantasyFootballClient client = mock(FantasyFootballClient.class);
		when(client.getMode()).thenReturn(ClientMode.REPLAY);
		when(client.getCommunication()).thenReturn(communication);
		ReplayLogicModule.ReplayCallbacks callbacks = mock(ReplayLogicModule.ReplayCallbacks.class);
		ReplayLogicModule module = new ReplayLogicModule(client);
		module.setCallbacks(callbacks);

		module.handleCommand(new ServerCommandStatus(ServerStatus.DO_OVER_UNAVAILABLE, null));

		verify(callbacks).doOverUnavailable(ServerStatus.DO_OVER_UNAVAILABLE);
		verifyNoMoreInteractions(callbacks);
		verify(communication, never()).sendCloseSession();
	}
}
