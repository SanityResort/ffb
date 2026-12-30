package com.fumbbl.ffb.test;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.Pushback;
import com.fumbbl.ffb.ReRollSources;
import com.fumbbl.ffb.ReRolledActions;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.net.commands.ClientCommand;
import com.fumbbl.ffb.net.commands.ClientCommandIllegalProcedure;
import com.fumbbl.ffb.net.commands.ClientCommandUseReRoll;
import com.fumbbl.ffb.net.commands.ClientCommandUseSkill;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.option.GameOptionBoolean;
import com.fumbbl.ffb.option.GameOptionId;
import com.fumbbl.ffb.report.IReport;
import com.fumbbl.ffb.report.ReportTimeoutEnforced;
import com.fumbbl.ffb.report.mixed.ReportThrowAtStallingPlayer;
import com.fumbbl.ffb.report.mixed.ReportTurnEnd;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.SessionManager;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.util.UtilPlayer;

import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Verifies that a timeout enforced by the waiting coach ends the turn of the acting coach at the next safe point,
 * without another command from the acting coach.
 */
public class TimeoutEnforcementTest {

	private static final FieldCoordinate RUNNER_START = new FieldCoordinate(12, 7);

	private TestServer testServer;
	private Session homeSession;
	private Session awaySession;

	@BeforeEach
	public void setUp() throws Exception {
		testServer = new TestServer();
		homeSession = mock(Session.class);
		awaySession = mock(Session.class);
	}

	@Test
	public void timeoutInPlayerSelectionEndsTurnImmediately() {
		GameState state = start(builder("BB2025"));

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
	}

	@Test
	public void timeoutInPlayerSelectionAppliesStallingCheck() {
		// the ball carrier has a free path to the end zone
		GameState state = start(new GameStateBuilder(testServer.getGameState()).withRule("BB2025")
			.withWeather(Weather.NICE).withBallAt(22, 7)
			.withTeam(true, team -> team.player("staller", player -> player.at(22, 7).stats(6, 3, 3, 3, 8)))
			.withTeam(false, team -> team.player("opponent", player -> player.at(2, 1).stats(6, 3, 3, 5, 8))));
		state.getGame().getTurnDataHome().setTurnNr(2);
		state.getGame().getOptions().addOption(
			new GameOptionBoolean(GameOptionId.ENABLE_STALLING_CHECK).setValue(true));
		// the rock misses
		TestRolls.on(state).general(1);

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(1, reports(state, ReportThrowAtStallingPlayer.class));
	}

	@Test
	public void timeoutWhileMovingEndsTurnImmediately() {
		GameState state = start(builder("BB2025").withBallAt(12, 7));
		Game game = state.getGame();
		respond(state, Commands.selectPlayer("runner", PlayerAction.MOVE));
		respond(state, Commands.move("runner", RUNNER_START, new FieldCoordinate(13, 7)));
		assertEquals(StepId.INIT_MOVING, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(PlayerState.STANDING, playerState(state, "runner").getBase());
		assertTrue(UtilPlayer.hasBall(game, game.getPlayerById("runner")));
	}

	@Test
	public void timeoutDuringBlockDialogEndsTurnOnceBlockIsResolved() {
		GameState state = start(builder("BB2025"));
		respond(state, Commands.selectPlayer("blocker", PlayerAction.BLOCK));
		TestRolls.on(state).block("pushback");
		respond(state, Commands.block("blocker", "victim"));

		enforceTimeout(state);

		// an unanswered dialog still blocks the turn
		assertTrue(state.getGame().isHomePlaying());
		assertEquals(StepId.BLOCK_ROLL, state.getCurrentStep().getId());

		respond(state, Commands.blockChoice(0));
		respond(state, Commands.pushback(new Pushback("victim", new FieldCoordinate(9, 2))));
		assertTrue(state.getGame().isHomePlaying());
		respond(state, Commands.followup(false));

		assertEquals(new FieldCoordinate(9, 2),
			state.getGame().getFieldModel().getPlayerCoordinate(state.getGame().getPlayerById("victim")));
		assertTurnPassedToAwayTeam(state);
	}

	@Test
	public void timeoutDuringReRollDialogDoesNotWaitForTheNextMove() {
		GameState state = start(builder("BB2025"));
		state.getGame().getTurnDataHome().setReRolls(1);
		respond(state, Commands.selectPlayer("dodger", PlayerAction.MOVE));
		TestRolls.on(state).general(1);
		respond(state, Commands.move("dodger", new FieldCoordinate(10, 12), new FieldCoordinate(9, 12)));
		assertNotNull(state.getGame().getDialogParameter());

		enforceTimeout(state);
		assertTrue(state.getGame().isHomePlaying());

		TestRolls.on(state).general(6);
		respond(state, new ClientCommandUseReRoll(ReRolledActions.DODGE,
			ReRollSources.TEAM_RE_ROLL));

		assertEquals(new FieldCoordinate(9, 12),
			state.getGame().getFieldModel().getPlayerCoordinate(state.getGame().getPlayerById("dodger")));
		assertTurnPassedToAwayTeam(state);
	}

	@Test
	public void timeoutDuringPassEndsTurnAfterThePass() {
		GameState state = start(builder("BB2025").withBallAt(12, 7));
		Game game = state.getGame();
		game.getTurnDataHome().setReRolls(1);
		respond(state, Commands.selectPlayer("runner", PlayerAction.PASS_MOVE));
		// inaccurate pass
		TestRolls.on(state).general(2);
		respond(state, Commands.pass("runner", new FieldCoordinate(14, 7)));
		assertNotNull(game.getDialogParameter());

		enforceTimeout(state);
		assertTrue(game.isHomePlaying());

		// accurate pass, catch
		TestRolls.on(state).general(6, 6);
		respond(state, new ClientCommandUseReRoll(ReRolledActions.PASS,
			ReRollSources.TEAM_RE_ROLL));

		assertTrue(UtilPlayer.hasBall(game, game.getPlayerById("catcher")));
		assertTurnPassedToAwayTeam(state);
	}

	@Test
	public void timeoutOfActingCoachIsIgnored() {
		GameState state = start(builder("BB2025"));
		state.getGame().setTimeoutPossible(true);

		respond(state, new ClientCommandIllegalProcedure());

		assertTrue(state.getGame().isHomePlaying());
		assertFalse(state.getGame().isTimeoutEnforced());
		assertTrue(state.getGame().isTimeoutPossible());
		assertEquals(0, reports(state, ReportTimeoutEnforced.class));
	}

	@Test
	public void timeoutIsOnlyEnforcedOncePerTurn() {
		GameState state = start(builder("BB2025"));
		respond(state, Commands.selectPlayer("blocker", PlayerAction.BLOCK));
		TestRolls.on(state).block("pushback");
		respond(state, Commands.block("blocker", "victim"));

		enforceTimeout(state);
		enforceTimeout(state);

		assertEquals(1, reports(state, ReportTimeoutEnforced.class));
	}

	@Test
	public void touchdownWithEnforcedTimeoutEndsTurnOnce() {
		GameState state = start(builder("BB2025").withBallAt(24, 12));
		Game game = state.getGame();
		game.getTurnDataHome().setReRolls(1);
		respond(state, Commands.selectPlayer("scorer", PlayerAction.MOVE));
		TestRolls.on(state).general(1);
		respond(state, Commands.move("scorer", new FieldCoordinate(24, 12), new FieldCoordinate(25, 12)));
		assertNotNull(game.getDialogParameter());

		enforceTimeout(state);
		TestRolls.on(state).general(6);
		respond(state, new ClientCommandUseReRoll(ReRolledActions.DODGE,
			ReRollSources.TEAM_RE_ROLL));

		assertEquals(1, game.getGameResult().getTeamResultHome().getScore());
		assertEquals(1, reports(state, ReportTurnEnd.class));
		assertFalse(game.isTimeoutEnforced());
	}

	@Test
	public void timeoutDoesNotEndTurnImmediatelyIn2020() {
		GameState state = start(builder("BB2020"));
		Game game = state.getGame();

		enforceTimeout(state);

		assertTrue(game.isHomePlaying());
		assertTrue(game.isTimeoutEnforced());
		assertEquals(StepId.INIT_SELECTING, state.getCurrentStep().getId());

		respond(state, Commands.selectPlayer("runner", PlayerAction.MOVE));

		assertTurnPassedToAwayTeam(state);
	}

	@Test
	public void timeoutWhileMovingDoesNotEndActivationIn2020() {
		GameState state = start(builder("BB2020"));
		respond(state, Commands.selectPlayer("runner", PlayerAction.MOVE));
		respond(state, Commands.move("runner", RUNNER_START, new FieldCoordinate(13, 7)));

		enforceTimeout(state);
		assertEquals(StepId.INIT_MOVING, state.getCurrentStep().getId());

		respond(state, Commands.selectPlayer(null, null));

		assertTrue(state.getGame().isHomePlaying());
		assertEquals(StepId.INIT_SELECTING, state.getCurrentStep().getId());
	}

	@Test
	public void timeoutOfActingCoachIsStillAcceptedIn2020() {
		GameState state = start(builder("BB2020"));
		state.getGame().setTimeoutPossible(true);

		respond(state, new ClientCommandIllegalProcedure());

		assertTrue(state.getGame().isTimeoutEnforced());
	}

	@Test
	public void timeoutWhileSelectingBlitzTargetEndsTurn() {
		GameState state = start(builder("BB2025"));
		respond(state, Commands.selectPlayer("blocker", PlayerAction.BLITZ_MOVE));
		assertEquals(StepId.SELECT_BLITZ_TARGET, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(TurnMode.REGULAR, state.getGame().getTurnMode());
	}

	@Test
	public void timeoutAfterPickingUpTeamMatePutsThemBackDown() {
		GameState state = start(new GameStateBuilder(testServer.getGameState()).withRule("BB2025")
			.withWeather(Weather.NICE)
			.withTeam(true, team -> team
				.player("thrower", player -> player.at(10, 7).stats(4, 5, 5, 5, 10).skill("Throw Team-Mate"))
				.player("thrown", player -> player.at(11, 7).stats(6, 2, 3, 5, 7).skill("Right Stuff")))
			.withTeam(false, team -> team.player("opponent", player -> player.at(20, 1).stats(6, 3, 3, 5, 8))));
		respond(state, Commands.selectPlayer("thrower", PlayerAction.THROW_TEAM_MATE_MOVE));
		respond(state, Commands.pickUpTeamMate("thrower", "thrown"));
		assertEquals(PlayerState.PICKED_UP, playerState(state, "thrown").getBase());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(PlayerState.STANDING, playerState(state, "thrown").getBase());
		assertEquals(new FieldCoordinate(11, 7),
			state.getGame().getFieldModel().getPlayerCoordinate(state.getGame().getPlayerById("thrown")));
	}

	@Test
	public void timeoutDuringFuriousOutburstDialogEndsTurn() {
		assertDeclaredActionIsEnded("Furious Outburst", PlayerAction.FURIOUS_OUTPBURST, StepId.INIT_FURIOUS_OUTBURST);
	}

	@Test
	public void timeoutDuringPuntEndsTurn() {
		GameState state = start(builderWithSkill("Punt").withBallAt(10, 7));
		respond(state, Commands.selectPlayer("star", PlayerAction.PUNT_MOVE));
		respond(state, Commands.move("star", new FieldCoordinate(10, 7), new FieldCoordinate(9, 7)));
		respond(state, Commands.selectPlayer("star", PlayerAction.PUNT));
		assertEquals(StepId.INIT_PUNT, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertTrue(UtilPlayer.hasBall(state.getGame(), state.getGame().getPlayerById("star")));
	}

	@Test
	public void timeoutDuringBlackInkDialogEndsTurn() {
		assertSpecialRuleIsDeclined("Black Ink", StepId.BLACK_INK);
	}

	@Test
	public void timeoutDuringZoatGazeDialogEndsTurn() {
		assertSpecialRuleIsDeclined("\"Excuse Me, Are You a Zoat?\"", StepId.AUTO_GAZE_ZOAT);
	}

	@Test
	public void timeoutDuringRaidingPartyEndsTurn() {
		assertSpecialRuleIsDeclined("Raiding Party", StepId.RAIDING_PARTY);
	}

	@Test
	public void timeoutDuringBlastinTargetSelectionEndsTurn() {
		assertSpecialRuleIsDeclined("\"Blastin' Solves Everything\"", StepId.THEN_I_STARTED_BLASTIN);
	}

	@Test
	public void timeoutDuringBlackInkWhileSelectingBlitzTargetEndsTurn() {
		GameState state = start(builderWithSkill("Black Ink"));
		respond(state, Commands.selectPlayer("star", PlayerAction.BLITZ_MOVE));
		useSkill(state, "Black Ink");
		assertEquals(StepId.BLACK_INK, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(TurnMode.REGULAR, state.getGame().getTurnMode());
	}

	@Test
	public void timeoutDuringHitAndRunEndsTurn() {
		GameState state = start(builderWithSkill("Hit And Run"));
		respond(state, Commands.selectPlayer("star", PlayerAction.BLOCK));
		TestRolls.on(state).block("pushback");
		respond(state, Commands.block("star", "victim"));
		respond(state, Commands.blockChoice(0));
		respond(state, Commands.pushback(new Pushback("victim", new FieldCoordinate(12, 7))));
		respond(state, Commands.followup(false));
		useSkill(state, "Hit And Run");
		assertEquals(StepId.HIT_AND_RUN, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(TurnMode.REGULAR, state.getGame().getTurnMode());
		assertEquals(PlayerState.STANDING, playerState(state, "victim").getBase());
	}

	@Test
	public void timeoutDuringPassBlockDoesNotCutThePassBlock() {
		GameState state = start(new GameStateBuilder(testServer.getGameState()).withRule("BB2025")
			.withWeather(Weather.NICE).withBallAt(11, 7)
			.withTeam(true, team -> team.player("passer", player -> player.at(11, 7).stats(6, 3, 3, 2, 8)))
			.withTeam(false, team -> team
				.player("defender", player -> player.at(16, 7).stats(6, 3, 3, 5, 8).skill("On The Ball"))));
		Game game = state.getGame();
		respond(state, Commands.selectPlayer("passer", PlayerAction.PASS_MOVE));
		respond(state, Commands.pass("passer", new FieldCoordinate(14, 7)));
		assertEquals(TurnMode.PASS_BLOCK, game.getTurnMode());
		assertFalse(game.isHomePlaying());

		// the passing coach is the waiting one for now
		game.setTimeoutPossible(true);
		respond(state, new ClientCommandIllegalProcedure());

		assertEquals(TurnMode.PASS_BLOCK, game.getTurnMode());
		assertFalse(game.isHomePlaying());
	}

	@Test
	public void timeoutDuringDialogEndsKickoffBlitz() {
		GameState state = start(builder("BB2025"));
		Game game = state.getGame();
		game.setTurnMode(TurnMode.BLITZ);
		game.getTurnDataHome().setReRolls(1);
		respond(state, Commands.selectPlayer("dodger", PlayerAction.MOVE));
		TestRolls.on(state).general(1);
		respond(state, Commands.move("dodger", new FieldCoordinate(10, 12), new FieldCoordinate(9, 12)));

		enforceTimeout(state);
		assertEquals("dodger", game.getActingPlayer().getPlayerId());
		TestRolls.on(state).general(6);
		respond(state, new ClientCommandUseReRoll(ReRolledActions.DODGE, ReRollSources.TEAM_RE_ROLL));

		// the kick-off sequence would continue here, it is not part of this test
		assertNull(game.getActingPlayer().getPlayerId());
		assertNull(state.getCurrentStep());
	}

	private void assertDeclaredActionIsEnded(String skill, PlayerAction action, StepId expectedStep) {
		GameState state = start(builderWithSkill(skill));
		respond(state, Commands.selectPlayer("star", action));
		assertEquals(expectedStep, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
	}

	private void assertSpecialRuleIsDeclined(String skill, StepId expectedStep) {
		GameState state = start(builderWithSkill(skill));
		respond(state, Commands.selectPlayer("star", PlayerAction.MOVE));
		useSkill(state, skill);
		assertEquals(expectedStep, state.getCurrentStep().getId());

		enforceTimeout(state);

		assertTurnPassedToAwayTeam(state);
		assertEquals(TurnMode.REGULAR, state.getGame().getTurnMode());
		assertFalse(playerState(state, "victim").isDistracted());
	}

	private GameStateBuilder builderWithSkill(String skill) {
		return new GameStateBuilder(testServer.getGameState()).withRule("BB2025").withWeather(Weather.NICE)
			.withTeam(true, team -> team
				.player("star", player -> player.at(10, 7).stats(6, 3, 3, 3, 8).skill(skill))
				.player("mate", player -> player.at(10, 9).stats(6, 3, 3, 3, 8)))
			.withTeam(false, team -> team
				.player("victim", player -> player.at(11, 7).stats(6, 3, 3, 5, 8))
				.player("other", player -> player.at(13, 9).stats(6, 3, 3, 5, 8)));
	}

	private GameStateBuilder builder(String rules) {
		return new GameStateBuilder(testServer.getGameState()).withRule(rules).withWeather(Weather.NICE)
			.withTeam(true, team -> team
				.player("runner", player -> player.at(12, 7).stats(6, 3, 3, 3, 8))
				.player("catcher", player -> player.at(14, 7).stats(6, 3, 3, 3, 8))
				.player("blocker", player -> player.at(7, 2).stats(6, 3, 3, 5, 8))
				.player("dodger", player -> player.at(10, 12).stats(6, 3, 3, 5, 8))
				.player("scorer", player -> player.at(24, 12).stats(6, 3, 3, 5, 8)))
			.withTeam(false, team -> team
				.player("victim", player -> player.at(8, 2).stats(6, 3, 3, 5, 8))
				.player("marker", player -> player.at(11, 12).stats(6, 3, 3, 5, 8))
				.player("goalkeeper", player -> player.at(23, 12).stats(6, 3, 3, 5, 8)));
	}

	private GameState start(GameStateBuilder builder) {
		GameState state = builder.build();
		state.getGame().setHomePlaying(true);
		SessionManager sessionManager = testServer.getServer().getSessionManager();
		sessionManager.addSession(homeSession, state.getId(), "homeCoach", ClientMode.PLAYER, true,
			Collections.emptyList());
		sessionManager.addSession(awaySession, state.getId(), "awayCoach", ClientMode.PLAYER, false,
			Collections.emptyList());
		StepEngine.start(state);
		return state;
	}

	private void respond(GameState state, ClientCommand command) {
		StepEngine.respond(state, command, homeSession);
	}

	private void useSkill(GameState state, String skill) {
		respond(state, new ClientCommandUseSkill(state.getGame().getRules().getSkillFactory().forName(skill), true, "star",
			null, false));
	}

	private void enforceTimeout(GameState state) {
		state.getGame().setTimeoutPossible(true);
		StepEngine.respond(state, new ClientCommandIllegalProcedure(), awaySession);
	}

	private void assertTurnPassedToAwayTeam(GameState state) {
		Game game = state.getGame();
		assertFalse(game.isHomePlaying());
		assertEquals(1, reports(state, ReportTurnEnd.class));
		assertNull(game.getActingPlayer().getPlayerId());
		assertNull(game.getDialogParameter());
		assertFalse(game.isTimeoutEnforced());
	}

	private PlayerState playerState(GameState state, String playerId) {
		Player<?> player = state.getGame().getPlayerById(playerId);
		return state.getGame().getFieldModel().getPlayerState(player);
	}

	private long reports(GameState state, Class<? extends IReport> reportClass) {
		return Arrays.stream(state.getGameLog().getServerCommands())
			.filter(command -> command instanceof ServerCommandModelSync)
			.flatMap(command -> Arrays.stream(((ServerCommandModelSync) command).getReportList().getReports()))
			.filter(reportClass::isInstance)
			.count();
	}
}
