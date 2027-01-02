package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.server.util.bb2025.TouchbackService;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The away team receives the ball, its second player can not hold it.
 */
class TouchbackServiceTest extends SetupServiceTestBase {

	private final TouchbackService service = new TouchbackService();

	@Test
	void ballIsGivenToAPlayerWhoCanHoldIt() {
		assertTrue(service.isLegalTarget(game, square("away1")));
		assertFalse(service.isLegalTarget(game, square("away2")));
		assertFalse(service.isLegalTarget(game, square("awayReserve")));
		assertFalse(service.isLegalTarget(game, square("home1")));
		assertFalse(service.isLegalTarget(game, new FieldCoordinate(18, 8)));
		assertFalse(service.isLegalTarget(game, null));
	}

	@Test
	void ballCanBePlacedAnywhereOnThePitchWithoutSuchAPlayer() {
		game.getFieldModel().setPlayerState(player("away1"), new PlayerState(PlayerState.PRONE));

		assertTrue(service.isLegalTarget(game, square("away1")));
		assertTrue(service.isLegalTarget(game, square("away2")));
		assertTrue(service.isLegalTarget(game, new FieldCoordinate(18, 8)));
		assertFalse(service.isLegalTarget(game, new FieldCoordinate(26, 8)));
		assertFalse(service.isLegalTarget(game, null));
	}
}
