package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.net.SessionManager;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.test.TestServer;

import org.eclipse.jetty.websocket.api.Session;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

/**
 * Sends commands with a session per coach, so the sender of each command matters.
 */
abstract class CommandTestBase {

	protected final Session homeCoach = mock(Session.class);
	protected final Session awayCoach = mock(Session.class);

	protected GameState state;
	protected Game game;

	protected void registerCoaches(TestServer testServer) {
		SessionManager sessionManager = testServer.getServer().getSessionManager();
		sessionManager.addSession(homeCoach, state.getId(), "homeCoach", ClientMode.PLAYER, true,
			Collections.emptyList());
		sessionManager.addSession(awayCoach, state.getId(), "awayCoach", ClientMode.PLAYER, false,
			Collections.emptyList());
	}

	protected void send(NetCommand command, Session session) {
		state.handleCommand(new ReceivedCommand(command, session));
	}

	/**
	 * Neither the step nor the game change, including everything that is part of a saved game.
	 */
	protected void assertIgnored(NetCommand command, Session session) {
		IStep step = state.getCurrentStep();
		String savedStep = step.toJsonValue().toString();
		String savedGame = game.toJsonValue().toString();
		Object dialog = game.getDialogParameter();

		send(command, session);

		assertSame(step, state.getCurrentStep());
		assertEquals(savedStep, step.toJsonValue().toString());
		assertEquals(savedGame, game.toJsonValue().toString());
		assertSame(dialog, game.getDialogParameter());
	}

	protected void assertStep(StepId stepId) {
		assertEquals(stepId, state.getCurrentStep().getId());
	}

	protected FieldCoordinate square(String playerId) {
		return game.getFieldModel().getPlayerCoordinate(game.getPlayerById(playerId));
	}

	protected PlayerState playerState(String playerId) {
		return game.getFieldModel().getPlayerState(game.getPlayerById(playerId));
	}
}
