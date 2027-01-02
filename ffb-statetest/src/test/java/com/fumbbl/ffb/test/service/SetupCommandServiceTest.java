package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TeamSetup;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.net.commands.ClientCommandSetupPlayer;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.db.DbQueryFactory;
import com.fumbbl.ffb.server.db.DbStatementId;
import com.fumbbl.ffb.server.db.query.DbTeamSetupsQuery;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.util.bb2025.SetupCommandService;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SetupCommandServiceTest extends SetupServiceTestBase {

	private final SetupCommandService service = new SetupCommandService();

	@Test
	void standingAndReservePlayersCanBeSetUpInTheOwnHalf() {
		assertFalse(isRejected("home1", new FieldCoordinate(7, 7)));
		assertFalse(isRejected("homeReserve", new FieldCoordinate(7, 7)));
		assertFalse(isRejected("home1", new FieldCoordinate(5, 5)));
		assertTrue(isRejected("home1", new FieldCoordinate(15, 7)));
		assertTrue(isRejected("home1", new FieldCoordinate(6, 6)));
		assertTrue(isRejected("home1", null));
		assertTrue(isRejected("away1", new FieldCoordinate(7, 7)));
		assertTrue(isRejected(null, new FieldCoordinate(7, 7)));
	}

	@Test
	void playersInOtherStatesCanNotBeSetUp() {
		game.getFieldModel().setPlayerState(player("homeReserve"), new PlayerState(PlayerState.KNOCKED_OUT));

		assertTrue(isRejected("homeReserve", new FieldCoordinate(7, 7)));
	}

	@Test
	void playersWhoAreNotSelectableCanNotBeSetUp() {
		assertTrue(service.findSetupRejection(state, received("home1", new FieldCoordinate(7, 7)), player -> false)
			.isPresent());
	}

	@Test
	void placedPlayersAreStandingAndActive() {
		place("homeReserve", new FieldCoordinate(7, 7));

		assertEquals(new FieldCoordinate(7, 7), square("homeReserve"));
		assertEquals(PlayerState.STANDING, playerState("homeReserve").getBase());
		assertTrue(playerState("homeReserve").isActive());
	}

	@Test
	void playersMovedDuringQuickSnapAreInactive() {
		game.setHomePlaying(false);
		game.setTurnMode(TurnMode.QUICK_SNAP);

		place("away1", new FieldCoordinate(6, 5));

		assertEquals(new FieldCoordinate(19, 5), square("away1"));
		assertFalse(playerState("away1").isActive());
	}

	@Test
	void savedSetupsArePlacedWithoutIllegalSquares() {
		TeamSetup setup = new TeamSetup();
		setup.setTeamId("homeTeam");
		setup.addCoordinate(new FieldCoordinate(15, 5), player("home1").getNr());
		setup.addCoordinate(new FieldCoordinate(8, 8), player("homeReserve").getNr());

		service.loadTeamSetup(stateWithSavedSetup(setup), "name");

		assertEquals(FieldCoordinate.RSV_HOME_X, square("home1").getX());
		assertEquals(PlayerState.RESERVE, playerState("home1").getBase());
		assertEquals(FieldCoordinate.RSV_HOME_X, square("home2").getX());
		assertEquals(new FieldCoordinate(8, 8), square("homeReserve"));
	}

	private GameState stateWithSavedSetup(TeamSetup setup) {
		DbTeamSetupsQuery query = mock(DbTeamSetupsQuery.class);
		when(query.execute("homeTeam", "name")).thenReturn(setup);
		DbQueryFactory queryFactory = mock(DbQueryFactory.class);
		when(queryFactory.getStatement(DbStatementId.TEAM_SETUPS_QUERY)).thenReturn(query);
		FantasyFootballServer server = mock(FantasyFootballServer.class);
		when(server.getDbQueryFactory()).thenReturn(queryFactory);
		GameState gameState = mock(GameState.class);
		when(gameState.getServer()).thenReturn(server);
		when(gameState.getGame()).thenReturn(game);
		return gameState;
	}

	private void place(String playerId, FieldCoordinate coordinate) {
		service.placePlayer(game, new ClientCommandSetupPlayer(playerId, coordinate));
	}

	private boolean isRejected(String playerId, FieldCoordinate coordinate) {
		return service.findSetupRejection(state, received(playerId, coordinate), player -> true).isPresent();
	}

	private ReceivedCommand received(String playerId, FieldCoordinate coordinate) {
		return new ReceivedCommand(new ClientCommandSetupPlayer(playerId, coordinate), null);
	}
}
