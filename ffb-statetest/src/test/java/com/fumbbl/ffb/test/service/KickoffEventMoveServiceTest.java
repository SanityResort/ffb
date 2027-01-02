package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.server.util.bb2025.KickoffEventMoveService;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KickoffEventMoveServiceTest extends SetupServiceTestBase {

	private static final FieldCoordinate BALL_SQUARE = new FieldCoordinate(9, 9);

	private final KickoffEventMoveService service = new KickoffEventMoveService();

	@Test
	void openPlayersAreActiveAndOnThePitch() {
		deactivate("home2");
		game.getFieldModel().setPlayerState(player("homeReserve"), playerState("homeReserve").changeActive(true));

		assertEquals(Collections.singletonMap("home1", new FieldCoordinate(5, 5)), service.findOpenPlayers(game));
	}

	@Test
	void highKickAllowsTheBallAndTheOriginalSquare() {
		game.getFieldModel().setBallCoordinate(BALL_SQUARE);
		Map<String, FieldCoordinate> openPlayers = Collections.singletonMap("home1", new FieldCoordinate(5, 5));

		assertFalse(isHighKickRejected("home1", BALL_SQUARE, openPlayers));
		assertFalse(isHighKickRejected("home1", new FieldCoordinate(5, 5), openPlayers));
		assertTrue(isHighKickRejected("home1", new FieldCoordinate(9, 8), openPlayers));
		assertTrue(isHighKickRejected("home2", BALL_SQUARE, openPlayers));
	}

	@Test
	void quickSnapAllowsAdjacentSquaresOnThePitch() {
		game.getFieldModel().setPlayerCoordinate(player("home1"), new FieldCoordinate(12, 0));

		assertFalse(isQuickSnapRejected("home1", new FieldCoordinate(13, 1)));
		assertFalse(isQuickSnapRejected("home1", new FieldCoordinate(12, 0)));
		assertTrue(isQuickSnapRejected("home1", new FieldCoordinate(12, 2)));
		assertTrue(isQuickSnapRejected("home1", new FieldCoordinate(12, -1)));
		assertTrue(isQuickSnapRejected("homeReserve", new FieldCoordinate(0, 0)));
	}

	@Test
	void quickSnapDoesNotAllowInactivePlayers() {
		deactivate("home1");

		assertTrue(isQuickSnapRejected("home1", new FieldCoordinate(5, 6)));
	}

	private void deactivate(String playerId) {
		game.getFieldModel().setPlayerState(player(playerId), playerState(playerId).changeActive(false));
	}

	private boolean isHighKickRejected(String playerId, FieldCoordinate target,
		Map<String, FieldCoordinate> openPlayers) {
		return service.findHighKickRejection(game, player(playerId), target, openPlayers).isPresent();
	}

	private boolean isQuickSnapRejected(String playerId, FieldCoordinate target) {
		return service.findQuickSnapRejection(game, player(playerId), target).isPresent();
	}
}
