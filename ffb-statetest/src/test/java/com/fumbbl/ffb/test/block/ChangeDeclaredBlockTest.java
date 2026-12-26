package com.fumbbl.ffb.test.block;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.net.commands.ClientCommandBloodlustAction;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.report.ReportPlayerAction;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.StepEngine;
import com.fumbbl.ffb.test.TestRolls;
import com.fumbbl.ffb.test.TestServer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Changing the action of a player that already declared one, without deselecting the player in between. Third party
 * clients do this directly, the FFB client only after a failed Bloodlust roll.
 */
public class ChangeDeclaredBlockTest {

	private static final String PLAYER = "home1";
	private static final String OPPONENT = "away1";
	private static final FieldCoordinate START = new FieldCoordinate(7, 7);
	private static final FieldCoordinate TARGET = new FieldCoordinate(6, 7);

	private TestServer testServer;

	@BeforeEach
	public void setUp() throws Exception {
		testServer = new TestServer();
	}

	@Test
	public void changingBlockToMoveLogsTheMoveAndRemovesTheBlockDice() {
		GameState state = buildState(null);
		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLOCK));
		assertEquals(1, diceDecorations(state));

		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.MOVE));

		assertEquals(PlayerAction.MOVE, state.getGame().getActingPlayer().getPlayerAction());
		assertEquals(0, diceDecorations(state));

		TestRolls.on(state).general(6);
		StepEngine.respond(state, Commands.move(PLAYER, START, TARGET));

		assertEquals(TARGET,
			state.getGame().getFieldModel().getPlayerCoordinate(state.getGame().getPlayerById(PLAYER)));
		assertEquals(0, diceDecorations(state));
		assertEquals(Arrays.asList(PlayerAction.BLOCK, PlayerAction.MOVE), loggedActions(state));
	}

	@Test
	public void changingBlockToBlitzLogsTheBlitz() {
		GameState state = buildState(null);
		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLOCK));

		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLITZ_MOVE));

		assertEquals(Arrays.asList(PlayerAction.BLOCK, PlayerAction.BLITZ_MOVE), loggedActions(state));
	}

	@Test
	public void changingMoveToBlockShowsTheBlockDice() {
		GameState state = buildState(null);
		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.MOVE));

		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLOCK));

		assertEquals(1, diceDecorations(state));
		assertEquals(Arrays.asList(PlayerAction.MOVE, PlayerAction.BLOCK), loggedActions(state));
	}

	@Test
	public void declaringTheSameActionAgainIsNotLoggedTwice() {
		GameState state = buildState(null);
		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLOCK));

		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLOCK));

		assertEquals(1, diceDecorations(state));
		assertEquals(Collections.singletonList(PlayerAction.BLOCK), loggedActions(state));
	}

	@Test
	public void changingBlockToMoveInTheBloodlustDialogLogsTheMoveAndRemovesTheBlockDice() {
		GameState state = failBloodlustOnBlock();

		StepEngine.respond(state, new ClientCommandBloodlustAction(true));

		assertEquals(PlayerAction.MOVE, state.getGame().getActingPlayer().getPlayerAction());
		assertEquals(0, diceDecorations(state));
		assertEquals(Arrays.asList(PlayerAction.BLOCK, PlayerAction.MOVE), loggedActions(state));
	}

	private GameState failBloodlustOnBlock() {
		GameState state = buildState("Bloodlust");
		StepEngine.respond(state, Commands.selectPlayer(PLAYER, PlayerAction.BLOCK));
		TestRolls.on(state).general(1);
		StepEngine.respond(state, Commands.block(PLAYER, OPPONENT));
		return state;
	}

	private int diceDecorations(GameState state) {
		return state.getGame().getFieldModel().getDiceDecorations().length;
	}

	private List<PlayerAction> loggedActions(GameState state) {
		return Arrays.stream(state.getGameLog().getServerCommands())
			.filter(command -> command instanceof ServerCommandModelSync)
			.flatMap(command -> Arrays.stream(((ServerCommandModelSync) command).getReportList().getReports()))
			.filter(report -> report instanceof ReportPlayerAction)
			.map(report -> ((ReportPlayerAction) report).getPlayerAction())
			.collect(Collectors.toList());
	}

	private GameState buildState(String skill) {
		GameState state = new GameStateBuilder(testServer.getGameState())
			.withRule("BB2025")
			.withWeather(Weather.NICE)
			.withTeam(true, team -> team
				.player(PLAYER, player -> {
					player.at(7, 7).stats(6, 3, 3, 5, 8);
					if (skill != null) {
						player.skill(skill);
					}
				}))
			.withTeam(false, team -> team
				.player(OPPONENT, player -> player.at(8, 7).stats(6, 3, 3, 5, 8)))
			.build();
		StepEngine.start(state);
		return state;
	}
}
