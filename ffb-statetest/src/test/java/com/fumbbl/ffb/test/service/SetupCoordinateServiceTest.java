package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TeamSetup;
import com.fumbbl.ffb.server.util.bb2025.SetupCoordinateService;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetupCoordinateServiceTest extends SetupServiceTestBase {

	private final SetupCoordinateService service = new SetupCoordinateService();
	private final Map<String, FieldCoordinate> coordinates = new HashMap<>();

	@Test
	void teamsUseTheirOwnHalfAndReserves() {
		assertTrue(service.isLegalCoordinate(game, game.getTeamHome(), new FieldCoordinate(12, 14)));
		assertTrue(service.isLegalCoordinate(game, game.getTeamHome(), new FieldCoordinate(-1, 0)));
		assertFalse(service.isLegalCoordinate(game, game.getTeamHome(), new FieldCoordinate(13, 5)));
		assertFalse(service.isLegalCoordinate(game, game.getTeamHome(), new FieldCoordinate(30, 0)));
		assertFalse(service.isLegalCoordinate(game, game.getTeamHome(), new FieldCoordinate(-1, -1)));
		assertFalse(service.isLegalCoordinate(game, game.getTeamHome(), null));
		assertTrue(service.isLegalCoordinate(game, game.getTeamAway(), new FieldCoordinate(13, 5)));
		assertTrue(service.isLegalCoordinate(game, game.getTeamAway(), new FieldCoordinate(30, 0)));
		assertFalse(service.isLegalCoordinate(game, game.getTeamAway(), new FieldCoordinate(12, 5)));
	}

	@Test
	void coordinatesOfTheAwayTeamAreMirrored() {
		FieldCoordinate square = new FieldCoordinate(5, 5);

		assertEquals(square, service.toServerCoordinate(game, game.getTeamHome(), square));
		assertEquals(new FieldCoordinate(20, 5), service.toServerCoordinate(game, game.getTeamAway(), square));
		assertNull(service.toServerCoordinate(game, game.getTeamAway(), null));
	}

	@Test
	void playersCanSwapSquares() {
		coordinates.put("home1", new FieldCoordinate(6, 6));
		coordinates.put("home2", new FieldCoordinate(5, 5));

		assertTrue(apply());

		assertEquals(new FieldCoordinate(6, 6), square("home1"));
		assertEquals(new FieldCoordinate(5, 5), square("home2"));
	}

	@Test
	void playersEnterAndLeaveTheReserves() {
		coordinates.put("home1", new FieldCoordinate(-1, 0));
		coordinates.put("homeReserve", new FieldCoordinate(5, 5));

		assertTrue(apply());

		assertEquals(new FieldCoordinate(-1, 0), square("home1"));
		assertEquals(PlayerState.RESERVE, playerState("home1").getBase());
		assertEquals(new FieldCoordinate(5, 5), square("homeReserve"));
		assertEquals(PlayerState.STANDING, playerState("homeReserve").getBase());
		assertTrue(playerState("homeReserve").isActive());
	}

	@Test
	void playersAreAddedToTheReservesIfTheirPlaceIsTaken() {
		coordinates.put("home1", new FieldCoordinate(-1, 0));

		assertTrue(apply());

		assertEquals(new FieldCoordinate(-1, 1), square("home1"));
	}

	@Test
	void twoPlayersCanNotBePlacedOnTheSameSquare() {
		coordinates.put("home1", new FieldCoordinate(8, 8));
		coordinates.put("home2", new FieldCoordinate(8, 8));

		assertFalse(apply());

		assertEquals(1, game.getFieldModel().getPlayers(new FieldCoordinate(8, 8)).size());
	}

	@Test
	void ignoredMovesBlockTheSquareForOtherPlayers() {
		coordinates.put("home1", new FieldCoordinate(20, 5));
		coordinates.put("home2", new FieldCoordinate(5, 5));
		coordinates.put("homeReserve", new FieldCoordinate(6, 6));

		assertFalse(apply());

		assertEquals(new FieldCoordinate(5, 5), square("home1"));
		assertEquals(new FieldCoordinate(6, 6), square("home2"));
		assertEquals(new FieldCoordinate(-1, 0), square("homeReserve"));
	}

	@Test
	void illegalEntriesDoNotPreventLegalOnes() {
		coordinates.put("unknown", new FieldCoordinate(1, 1));
		coordinates.put("away1", new FieldCoordinate(2, 2));
		coordinates.put("home1", null);
		coordinates.put("home2", new FieldCoordinate(7, 7));

		assertFalse(apply());

		assertEquals(new FieldCoordinate(20, 5), square("away1"));
		assertEquals(new FieldCoordinate(5, 5), square("home1"));
		assertEquals(new FieldCoordinate(7, 7), square("home2"));
	}

	@Test
	void onlySelectablePlayersAreMoved() {
		coordinates.put("home1", new FieldCoordinate(5, 5));
		coordinates.put("home2", new FieldCoordinate(7, 7));

		assertTrue(service.applyCoordinates(game, coordinates, player -> player == player("home2")));
		coordinates.put("home1", new FieldCoordinate(8, 8));
		assertFalse(service.applyCoordinates(game, coordinates, player -> player == player("home2")));

		assertEquals(new FieldCoordinate(5, 5), square("home1"));
		assertEquals(new FieldCoordinate(7, 7), square("home2"));
	}

	@Test
	void illegalCoordinatesAreRemovedFromSavedSetups() {
		TeamSetup setup = new TeamSetup();
		setup.setName("name");
		setup.setTeamId("homeTeam");
		setup.addCoordinate(new FieldCoordinate(5, 5), 1);
		setup.addCoordinate(new FieldCoordinate(5, 5), 2);
		setup.addCoordinate(new FieldCoordinate(13, 5), 3);
		setup.addCoordinate(new FieldCoordinate(-1, 5), 4);
		setup.addCoordinate(new FieldCoordinate(6, 6), 5);

		TeamSetup legalSetup = service.removeIllegalCoordinates(setup);

		assertEquals("name", legalSetup.getName());
		assertEquals("homeTeam", legalSetup.getTeamId());
		assertEquals(2, legalSetup.getPlayerNumbers().length);
		assertEquals(new FieldCoordinate(6, 6), legalSetup.getCoordinate(5));
	}

	private boolean apply() {
		return service.applyCoordinates(game, coordinates, player -> true);
	}
}
