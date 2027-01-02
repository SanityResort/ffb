package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.PlayerChoiceMode;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogPlayerChoiceParameter;
import com.fumbbl.ffb.kickoff.bb2025.KickoffResult;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.net.commands.ClientCommandPlayerChoice;
import com.fumbbl.ffb.net.commands.ClientCommandSetupPlayer;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepFactory;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.TestRolls;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The home team kicks, so the away team acts during High Kick and Quick Snap, sending coordinates as seen by its client.
 */
class KickoffEventValidationTest extends KickoffCommandTestBase {

	private static final FieldCoordinate BALL_SQUARE = new FieldCoordinate(20, 7);

	@Test
	void highKickPlacesOneOpenPlayerUnderTheBall() {
		startEvent(KickoffResult.HIGH_KICK);

		send(place("away" + PLAYER, 5, 7), awayCoach);
		assertEquals(BALL_SQUARE, square("away" + PLAYER));

		// the client returns the first player before selecting another one
		send(place("away" + PLAYER, 3, 1), awayCoach);
		send(place("away" + OTHER_PLAYER, 5, 7), awayCoach);
		assertEquals(new FieldCoordinate(22, 1), square("away" + PLAYER));
		assertEquals(BALL_SQUARE, square("away" + OTHER_PLAYER));

		send(Commands.endTurn(TurnMode.HIGH_KICK), awayCoach);
		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
	}

	@Test
	void highKickDoesNotAllowOtherMoves() {
		startEvent(KickoffResult.HIGH_KICK);

		assertIgnored(place("away" + PLAYER, 5, 7), homeCoach);
		assertIgnored(place("home" + PLAYER, 20, 7), homeCoach);
		assertIgnored(place("away" + PLAYER, 5, 8), awayCoach);
		assertIgnored(new ClientCommandSetupPlayer("away" + PLAYER, reserveSquare(5)), awayCoach);
		assertIgnored(new ClientCommandSetupPlayer("away" + PLAYER, null), awayCoach);
		assertIgnored(place("away" + LINE_PLAYER, 5, 7), awayCoach);
		assertIgnored(place("away" + RESERVE_BLITZER, 5, 7), awayCoach);

		send(place("away" + PLAYER, 5, 7), awayCoach);
		assertIgnored(place("away" + OTHER_PLAYER, 5, 7), awayCoach);
	}

	@Test
	void highKickOfOlderSavedGamesCanBeContinued() {
		IStep step = startEvent(KickoffResult.HIGH_KICK);
		((Map<?, ?>) readField(step, "playersAtCoordinates")).clear();

		send(place("away" + PLAYER, 5, 7), awayCoach);

		assertEquals(BALL_SQUARE, square("away" + PLAYER));
	}

	@Test
	void quickSnapMovesEachOpenPlayerOnce() {
		TestRolls.on(state).general(1);
		startEvent(KickoffResult.QUICK_SNAP);

		send(place("away" + PLAYER, 4, 2), awayCoach);

		assertEquals(new FieldCoordinate(21, 2), square("away" + PLAYER));
		assertIgnored(place("away" + PLAYER, 5, 3), awayCoach);

		for (String playerNumber : new String[]{"4", "5", "6"}) {
			FieldCoordinate square = square("away" + playerNumber).transform();
			send(place("away" + playerNumber, square.getX() + 1, square.getY()), awayCoach);
		}
		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
	}

	@Test
	void quickSnapDoesNotCountIgnoredMoves() {
		startEvent(KickoffResult.QUICK_SNAP);

		assertIgnored(place("away" + PLAYER, 4, 2), homeCoach);
		assertIgnored(place("home" + PLAYER, 21, 2), homeCoach);
		assertIgnored(place("home" + PLAYER, 21, 2), awayCoach);
		assertIgnored(place("away" + PLAYER, 6, 6), awayCoach);
		assertIgnored(place("away" + PLAYER, 3, 1), awayCoach);
		assertIgnored(new ClientCommandSetupPlayer("away" + LAST_PLAYER, reserveSquare(7)), awayCoach);
		assertIgnored(new ClientCommandSetupPlayer("away" + PLAYER, null), awayCoach);
		assertIgnored(place("away" + LINE_PLAYER, 11, 6), awayCoach);
		assertIgnored(place("away" + RESERVE_BLITZER, 0, 1), awayCoach);
		assertIgnored(place("unknown", 4, 2), awayCoach);
		assertEquals(TurnMode.QUICK_SNAP, game.getTurnMode());
	}

	@Test
	void chargeAcceptsOnlyTheOfferedSelection() {
		TestRolls.on(state).general(1);
		state.getStepStack().push(new StepFactory(state).create(StepId.BLITZ_TURN, "blitz", null));
		startEvent(KickoffResult.CHARGE);

		assertChoiceIsValidated(PlayerChoiceMode.CHARGE, PlayerChoiceMode.SOLID_DEFENCE);

		send(Commands.playerChoice(PlayerChoiceMode.CHARGE, players("3", "4", "5", "6")), homeCoach);
		assertTrue(playerState("home3").isActive());
		assertFalse(playerState("home7").isActive());
	}

	@Test
	void solidDefenceAcceptsOnlyTheOfferedSelection() {
		TestRolls.on(state).general(1);
		startEvent(KickoffResult.SOLID_DEFENCE);

		assertChoiceIsValidated(PlayerChoiceMode.SOLID_DEFENCE, PlayerChoiceMode.CHARGE);

		send(Commands.playerChoice(PlayerChoiceMode.SOLID_DEFENCE, players("3", "4")), homeCoach);
		assertEquals(TurnMode.SOLID_DEFENCE, game.getTurnMode());
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.SOLID_DEFENCE, players("5")), homeCoach);
	}

	@Test
	void solidDefenceMovesOnlySelectedPlayers() {
		TestRolls.on(state).general(1);
		startEvent(KickoffResult.SOLID_DEFENCE);
		send(Commands.playerChoice(PlayerChoiceMode.SOLID_DEFENCE, players("3", "4")), homeCoach);
		assertEquals(PlayerState.RESERVE, playerState("home3").getBase());

		assertIgnored(place("home" + LINE_PLAYER, 5, 5), homeCoach);
		assertIgnored(place("home5", 5, 5), homeCoach);
		assertIgnored(place("home" + RESERVE_LINEMAN, 5, 5), homeCoach);
		assertIgnored(place("home3", 5, 5), awayCoach);
		assertIgnored(place("home3", 15, 5), homeCoach);

		Map<String, FieldCoordinate> coordinates = clientCoordinates(true);
		coordinates.put("home3", new FieldCoordinate(5, 1));
		coordinates.put("home4", new FieldCoordinate(5, 3));
		coordinates.put("home" + LINE_PLAYER, new FieldCoordinate(12, 5));
		coordinates.put("home" + RESERVE_LINEMAN, new FieldCoordinate(6, 6));
		send(endTurn(coordinates), homeCoach);

		assertEquals(new FieldCoordinate(5, 1), square("home3"));
		assertEquals(new FieldCoordinate(5, 3), square("home4"));
		assertEquals(new FieldCoordinate(12, 6), square("home" + LINE_PLAYER));
		assertFalse(FieldCoordinateBounds.FIELD.isInBounds(square("home" + RESERVE_LINEMAN)));
		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
	}

	@Test
	void solidDefenceCanBeDeclined() {
		startEvent(KickoffResult.SOLID_DEFENCE);

		send(Commands.playerChoice(PlayerChoiceMode.SOLID_DEFENCE), homeCoach);

		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
		assertNotEquals(StepId.APPLY_KICKOFF_RESULT, state.getCurrentStep().getId());
	}

	@Test
	void playerChoiceIsIgnoredDuringOtherEvents() {
		startEvent(KickoffResult.HIGH_KICK);

		assertIgnored(Commands.playerChoice(PlayerChoiceMode.SOLID_DEFENCE), awayCoach);
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.CHARGE), awayCoach);
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.FEED), awayCoach);
	}

	private void assertChoiceIsValidated(PlayerChoiceMode mode, PlayerChoiceMode otherMode) {
		assertEquals(4, ((DialogPlayerChoiceParameter) game.getDialogParameter()).getMaxSelects());
		assertIgnored(Commands.playerChoice(mode, players("3")), awayCoach);
		assertIgnored(Commands.playerChoice(otherMode, players("3")), homeCoach);
		assertIgnored(Commands.playerChoice(mode, players(LINE_PLAYER)), homeCoach);
		assertIgnored(Commands.playerChoice(mode, players("3", "3")), homeCoach);
		assertIgnored(Commands.playerChoice(mode, players("3", "4", "5", "6", "7")), homeCoach);
		ClientCommandPlayerChoice unknownPlayer = new ClientCommandPlayerChoice(mode, null);
		unknownPlayer.addPlayerId("unknown");
		assertIgnored(unknownPlayer, homeCoach);
	}

	private Player<?>[] players(String... numbers) {
		return Arrays.stream(numbers).map(number -> player("home" + number)).toArray(Player<?>[]::new);
	}

	private Object readField(IStep step, String name) {
		try {
			Field field = step.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return field.get(step);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private IStep startEvent(KickoffResult result) {
		game.getFieldModel().setBallCoordinate(BALL_SQUARE);
		IStep step = start(StepId.APPLY_KICKOFF_RESULT, StepParameter.from(StepParameterKey.GOTO_LABEL_ON_END, "end"),
			StepParameter.from(StepParameterKey.GOTO_LABEL_ON_BLITZ, "blitz"),
			StepParameter.from(StepParameterKey.KICKOFF_RESULT, result),
			StepParameter.from(StepParameterKey.TOUCHBACK, false));
		assertEquals(StepId.APPLY_KICKOFF_RESULT, step.getId());
		return step;
	}
}
