package com.fumbbl.ffb.server.net;

import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ReplaySessionManagerTest {

	private final ReplaySessionManager manager = new ReplaySessionManager();
	private final Session session = mock(Session.class);

	@Test
	void coachesAreOnlyFoundInTheirOwnReplay() {
		manager.addSession(session, "replay", "coach");
		manager.addSession(mock(Session.class), "other", "otherCoach");

		assertEquals(session, manager.sessionOfCoach("replay", "coach"));
		assertNull(manager.sessionOfCoach("replay", "otherCoach"));
		assertNull(manager.sessionOfCoach("missing", "coach"));
	}

	@Test
	void coachIsOnlyAuthenticatedWithTheVerifiedName() {
		manager.addSession(session, "replay", "coach");
		assertFalse(manager.isAuthenticated(session));

		manager.setAuthenticatedCoach(session, "somebodyElse");
		assertFalse(manager.isAuthenticated(session));

		manager.setAuthenticatedCoach(session, "Coach");
		assertTrue(manager.isAuthenticated(session));
	}

	@Test
	void removedSessionsAreForgotten() {
		manager.addSession(session, "replay", "coach");
		manager.setAuthenticatedCoach(session, "coach");

		manager.removeSession(session);
		manager.addSession(session, "replay", "coach");

		assertFalse(manager.isAuthenticated(session));
	}
}
