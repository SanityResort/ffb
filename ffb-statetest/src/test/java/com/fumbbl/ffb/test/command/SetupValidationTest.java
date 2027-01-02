package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogSetupErrorParameter;
import com.fumbbl.ffb.net.commands.ClientCommandSetupPlayer;
import com.fumbbl.ffb.net.commands.ClientCommandTeamSetupDelete;
import com.fumbbl.ffb.net.commands.ClientCommandTeamSetupLoad;
import com.fumbbl.ffb.net.commands.ClientCommandTeamSetupSave;
import com.fumbbl.ffb.server.DbUpdater;
import com.fumbbl.ffb.server.step.StepId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class SetupValidationTest extends KickoffCommandTestBase {

	private final DbUpdater dbUpdater = mock(DbUpdater.class);

	@BeforeEach
	void startSetup() {
		testServer.getServer().setDbUpdater(dbUpdater);
		game.setTurnMode(TurnMode.SETUP);
		game.setSetupOffense(true);
		start(StepId.SETUP);
	}

	@Test
	void coachesPlaceTheirPlayersAsSeenByTheirClient() {
		send(place("home" + PLAYER, 5, 5), homeCoach);
		send(new ClientCommandSetupPlayer("home" + OTHER_PLAYER, reserveSquare(5)), homeCoach);
		send(place("home" + RESERVE_BLITZER, 6, 6), homeCoach);

		assertEquals(new FieldCoordinate(5, 5), square("home" + PLAYER));
		assertEquals(reserveSquare(5), square("home" + OTHER_PLAYER));
		assertEquals(PlayerState.RESERVE, playerState("home" + OTHER_PLAYER).getBase());
		assertEquals(new FieldCoordinate(6, 6), square("home" + RESERVE_BLITZER));
		assertEquals(PlayerState.STANDING, playerState("home" + RESERVE_BLITZER).getBase());
		assertTrue(playerState("home" + RESERVE_BLITZER).isActive());

		game.setHomePlaying(false);
		send(place("away" + PLAYER, 5, 5), awayCoach);
		assertEquals(new FieldCoordinate(20, 5), square("away" + PLAYER));
	}

	@Test
	void playersOfTheOtherCoachCanNotBePlaced() {
		assertIgnored(place("home" + PLAYER, 5, 5), awayCoach);
		assertIgnored(place("away" + PLAYER, 5, 5), awayCoach);
		assertIgnored(place("away" + PLAYER, 5, 5), homeCoach);
		assertIgnored(place("unknown", 5, 5), homeCoach);
	}

	@Test
	void knockedOutPlayersCanNotBePlaced() {
		assertIgnored(place("home" + KNOCKED_OUT, 5, 5), homeCoach);
	}

	@Test
	void illegalSquaresAreIgnoredAndTheClientIsReset() {
		FieldCoordinate[] illegalSquares = {new FieldCoordinate(13, 5), new FieldCoordinate(5, 15),
			new FieldCoordinate(40, 5), new FieldCoordinate(FieldCoordinate.RSV_AWAY_X, 5),
			new FieldCoordinate(FieldCoordinate.KO_HOME_X, 5), new FieldCoordinate(3, 3), null};

		for (FieldCoordinate square : illegalSquares) {
			modelChanges.clear();
			assertIgnored(new ClientCommandSetupPlayer("home" + PLAYER, square), homeCoach);
			assertTrue(wasPositionSent("home" + PLAYER));
		}
	}

	@Test
	void droppingAPlayerOnTheSameSquareSendsThePosition() {
		modelChanges.clear();
		assertIgnored(place("home" + PLAYER, 3, 1), homeCoach);
		assertTrue(wasPositionSent("home" + PLAYER));
	}

	@Test
	void endTurnAppliesTheCoordinatesOfTheClient() {
		Map<String, FieldCoordinate> coordinates = clientCoordinates(true);
		coordinates.put("home" + PLAYER, new FieldCoordinate(3, 3));
		coordinates.put("home" + OTHER_PLAYER, new FieldCoordinate(3, 1));

		send(endTurn(coordinates), homeCoach);

		assertEquals(new FieldCoordinate(3, 3), square("home" + PLAYER));
		assertEquals(new FieldCoordinate(3, 1), square("home" + OTHER_PLAYER));
		assertFalse(game.isHomePlaying());
	}

	@Test
	void endTurnDoesNotMoveOpponents() {
		send(endTurn("away" + PLAYER, 30, 5), homeCoach);

		assertEquals(new FieldCoordinate(22, 1), square("away" + PLAYER));
		assertEquals(PlayerState.STANDING, playerState("away" + PLAYER).getBase());
	}

	@Test
	void endTurnDoesNotMovePlayersToIllegalSquares() {
		send(endTurn("home" + PLAYER, 20, 5), homeCoach);

		assertEquals(new FieldCoordinate(3, 1), square("home" + PLAYER));
	}

	@Test
	void endTurnIgnoresUnknownPlayers() {
		send(endTurn("unknown", 5, 5), homeCoach);

		assertFalse(game.isHomePlaying());
	}

	@Test
	void setupDoesNotEndWithAPlayerInTheOtherHalf() {
		game.getFieldModel().setPlayerCoordinate(player("home" + RESERVE_BLITZER), new FieldCoordinate(20, 7));

		send(endTurn(clientCoordinates(true)), homeCoach);

		assertTrue(game.isHomePlaying());
		assertTrue(game.getDialogParameter() instanceof DialogSetupErrorParameter);
	}

	@Test
	void savedSetupsOfTheActiveCoachCanNotBeChangedByTheOpponent() {
		assertIgnored(saveCommand(new FieldCoordinate(5, 5)), awayCoach);
		assertIgnored(new ClientCommandTeamSetupDelete("name"), awayCoach);
		assertIgnored(new ClientCommandTeamSetupLoad("name"), awayCoach);
		assertIgnored(new ClientCommandTeamSetupLoad(null), awayCoach);
		verify(dbUpdater, never()).add(any());
	}

	@Test
	void savedSetupsNeedACoordinateForEachPlayer() {
		assertIgnored(saveCommand(), homeCoach);
		verify(dbUpdater, never()).add(any());
	}

	@Test
	void activeCoachSavesDeletesAndListsSetups() {
		send(saveCommand(new FieldCoordinate(5, 5)), homeCoach);
		send(new ClientCommandTeamSetupDelete("name"), homeCoach);
		send(new ClientCommandTeamSetupLoad(null), homeCoach);

		verify(dbUpdater, times(3)).add(any());
	}

	private ClientCommandTeamSetupSave saveCommand(FieldCoordinate... coordinates) {
		return new ClientCommandTeamSetupSave("name", new int[]{1}, coordinates);
	}
}
