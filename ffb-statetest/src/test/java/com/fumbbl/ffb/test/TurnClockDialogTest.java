package com.fumbbl.ffb.test;

import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.IDialogParameter;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerChoiceMode;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.Pushback;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.dialog.DialogBlockRollPropertiesParameter;
import com.fumbbl.ffb.dialog.DialogFollowupChoiceParameter;
import com.fumbbl.ffb.dialog.DialogPlayerChoiceParameter;
import com.fumbbl.ffb.dialog.DialogSkillUseParameter;
import com.fumbbl.ffb.dialog.DialogUseApothecaryParameter;
import com.fumbbl.ffb.dialog.DialogUseInducementParameter;
import com.fumbbl.ffb.factory.InducementTypeFactory;
import com.fumbbl.ffb.factory.SkillFactory;
import com.fumbbl.ffb.inducement.Inducement;
import com.fumbbl.ffb.inducement.InducementType;
import com.fumbbl.ffb.inducement.Usage;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.TurnData;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.net.commands.ClientCommandFieldCoordinate;
import com.fumbbl.ffb.net.commands.ClientCommandUseSkill;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.util.UtilServerTimer;
import com.fumbbl.ffb.server.util.bb2025.TurnClockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The turn clock has to run while the coach whose turn it is decides and has to pause while the opponent decides.
 */
public class TurnClockDialogTest {

	private TestServer testServer;
	private GameState state;
	private Game game;

	private void setUpGame(Consumer<GameStateBuilder.TeamDef> home, Consumer<GameStateBuilder.TeamDef> away, int bx, int by, boolean homePlaying) {
		GameStateBuilder b = new GameStateBuilder(testServer.getGameState()).withRule("BB2025").withWeather(Weather.NICE);
		if (bx >= 0) b.withBallAt(bx, by);
		state = b.withTeam(true, home).withTeam(false, away).build();
		game = state.getGame();
		game.setHomePlaying(homePlaying);
		game.setStarted(new Date());
		UtilServerTimer.startTurnTimer(state, System.currentTimeMillis());
	}

	private Skill skill(String n) {
		return ((SkillFactory) game.<SkillFactory>getFactory(FactoryType.Factory.SKILL)).forName(n);
	}

	private void use(String s, boolean yes, String p) {
		StepEngine.respond(state, new ClientCommandUseSkill(skill(s), yes, p, null, false));
	}

	private void block(String a, String d, PlayerAction act) {
		StepEngine.start(state);
		StepEngine.respond(state, Commands.selectPlayer(a, act));
		StepEngine.respond(state, Commands.block(a, d));
	}

	private Consumer<GameStateBuilder.PlayerDef> pl(int x, int y, int st, String... sk) {
		return p -> { p.at(x, y).stats(6, st, 3, 4, 8); for (String s : sk) p.skill(s); };
	}

	private void push(String id, int x, int y) {
		StepEngine.respond(state, Commands.pushback(new Pushback(id, new FieldCoordinate(x, y))));
	}

	@BeforeEach
	public void setUp() throws Exception {
		testServer = new TestServer();
	}

	private void assertDialog(Class<? extends IDialogParameter> dialog) {
		assertTrue(dialog.isInstance(game.getDialogParameter()),
			"expected " + dialog.getSimpleName() + " but was " + game.getDialogParameter());
	}

	private void assertRunning(Class<? extends IDialogParameter> dialog) {
		assertDialog(dialog);
		assertRunning();
	}

	private void assertRunning() {
		assertNotEquals(0, state.getTurnTimeStarted(), "the clock has to run while the active coach decides");
		assertFalse(game.isWaitingForOpponent());
	}

	private void assertPaused(Class<? extends IDialogParameter> dialog) {
		assertDialog(dialog);
		assertPaused();
	}

	private void assertPaused() {
		assertEquals(0, state.getTurnTimeStarted(), "the clock has to pause while the opponent decides");
	}

	private void chooseBlock() {
		StepEngine.respond(state, Commands.blockChoice(0));
	}

	private void moveAway() {
		StepEngine.start(state);
		StepEngine.respond(state, Commands.selectPlayer("a", PlayerAction.MOVE));
		StepEngine.respond(state, Commands.move("a", new FieldCoordinate(7, 7), new FieldCoordinate(6, 7)));
	}

	private void knockDownDefender() {
		block("a", "d", PlayerAction.BLOCK);
		chooseBlock();
		push("d", 9, 7);
		StepEngine.respond(state, Commands.followup(false));
	}

	private void inducement(TurnData turnData, Usage usage) {
		InducementTypeFactory factory = game.getFactory(FactoryType.Factory.INDUCEMENT_TYPE);
		InducementType type = factory.allTypes().stream().filter(t -> t.hasUsage(usage)).findFirst().get();
		turnData.getInducementSet().addInducement(new Inducement(type, 1));
	}

	private Consumer<GameStateBuilder.TeamDef> attacker(String... skills) {
		return t -> t.player("a", pl(7, 7, 3, skills));
	}

	private Consumer<GameStateBuilder.TeamDef> defender(String... skills) {
		return t -> t.player("d", pl(8, 7, 3, skills));
	}

	@Test
	public void runsForArmourModifierOfTheActiveCoach() {
		setUpGame(attacker("Crushing Blow"), t -> t.player("d", p -> p.at(8, 7).stats(6, 3, 3, 4, 9)), -1, 0, true);
		TestRolls.on(state).block("pow").armor(4, 4).injury(1, 1);
		knockDownDefender();
		assertRunning(DialogSkillUseParameter.class);
	}

	@Test
	public void runsForOwnApothecary() {
		setUpGame(attacker(), defender(), -1, 0, true);
		game.getTurnDataHome().setApothecaries(1);
		TestRolls.on(state).block("skull").armor(6, 6).injury(6, 3);
		block("a", "d", PlayerAction.BLOCK);
		chooseBlock();
		assertRunning(DialogUseApothecaryParameter.class);
	}

	@Test
	public void pausesForApothecaryOfTheOpponent() {
		setUpGame(attacker(), defender(), -1, 0, true);
		game.getTurnDataAway().setApothecaries(1);
		TestRolls.on(state).block("pow").armor(6, 6).injury(6, 3);
		knockDownDefender();
		assertPaused(DialogUseApothecaryParameter.class);
		assertTrue(game.isWaitingForOpponent());
	}

	@Test
	public void runsForReRollOnRedDice() {
		setUpGame(attacker(), t -> t.player("d", pl(8, 7, 4)), -1, 0, true);
		game.getTurnDataHome().setReRolls(1);
		TestRolls.on(state).block("pushback", "pushback");
		block("a", "d", PlayerAction.BLOCK);
		assertRunning(DialogBlockRollPropertiesParameter.class);
	}

	@Test
	public void pausesForRedDiceChoiceOfTheOpponent() {
		setUpGame(attacker(), t -> t.player("d", pl(8, 7, 4)), -1, 0, true);
		TestRolls.on(state).block("pushback", "pushback");
		block("a", "d", PlayerAction.BLOCK);
		assertPaused(DialogBlockRollPropertiesParameter.class);
	}

	private void pass(boolean homePlaying, String skill) {
		Consumer<GameStateBuilder.TeamDef> passers = t -> t.player("t", pl(11, 7, 3, skill));
		Consumer<GameStateBuilder.TeamDef> others = t -> t.player("o", pl(20, 7, 3));
		setUpGame(homePlaying ? passers : others, homePlaying ? others : passers, 11, 7, homePlaying);
		TestRolls.on(state).general(1);
		StepEngine.start(state);
		StepEngine.respond(state, Commands.selectPlayer("t", PlayerAction.PASS_MOVE));
		FieldCoordinate target = new FieldCoordinate(14, 7);
		StepEngine.respond(state, Commands.pass("t", homePlaying ? target : target.transform()));
		assertRunning(DialogSkillUseParameter.class);
	}

	@Test
	public void runsForPassReRoll() {
		pass(true, "Pass");
	}

	@Test
	public void runsForSafePassOfTheHomeCoach() {
		pass(true, "Safe Pass");
	}

	@Test
	public void runsForSafePassOfTheAwayCoach() {
		pass(false, "Safe Pass");
	}

	@Test
	public void runsForIndomitable() {
		setUpGame(attacker("Dauntless", "Indomitable"), t -> t.player("d", pl(8, 7, 5)), -1, 0, true);
		TestRolls.on(state).general(6);
		block("a", "d", PlayerAction.BLOCK);
		assertRunning(DialogSkillUseParameter.class);
	}

	@Test
	public void runsForFuryOfTheBloodGod() {
		setUpGame(attacker("Unchannelled Fury", "Fury of the Blood God"), defender(), -1, 0, true);
		TestRolls.on(state).general(1);
		block("a", "d", PlayerAction.BLOCK);
		assertRunning(DialogSkillUseParameter.class);
	}

	private void chainPush(String skill) {
		setUpGame(t -> t.player("a", pl(7, 7, 3)).player("own", pl(9, 7, 3, skill)).player("o2", pl(9, 6, 3))
			.player("o3", pl(9, 8, 3)), defender(), -1, 0, true);
		TestRolls.on(state).block("pushback");
		block("a", "d", PlayerAction.BLOCK);
		chooseBlock();
		push("d", 9, 7);
		assertRunning(DialogSkillUseParameter.class);
	}

	@Test
	public void runsForSidestepOfOwnPlayer() {
		chainPush("Sidestep");
	}

	@Test
	public void runsForStandFirmOfOwnPlayer() {
		chainPush("Stand Firm");
	}

	private void ballAndChainAgainstOwnPlayer(String skill, String die) {
		setUpGame(t -> t.player("a", pl(7, 7, 7, "Ball and Chain")).player("own", pl(8, 7, 3, skill)),
			t -> t.player("x", pl(20, 7, 3)), -1, 0, true);
		StepEngine.start(state);
		StepEngine.respond(state, Commands.selectPlayer("a", PlayerAction.MOVE));
		TestRolls.on(state).general(3).block(die, die, die);
		StepEngine.respond(state, Commands.move("a", new FieldCoordinate(7, 7), new FieldCoordinate(8, 7)));
		chooseBlock();
		assertRunning(DialogSkillUseParameter.class);
	}

	@Test
	public void runsForWrestleAgainstOwnBallAndChain() {
		ballAndChainAgainstOwnPlayer("Wrestle", "bothdown");
	}

	@Test
	public void runsForStandFirmAgainstOwnBallAndChain() {
		ballAndChainAgainstOwnPlayer("Stand Firm", "pushback");
	}

	private void followUpAfterDeclined(String skill) {
		setUpGame(attacker(), defender(skill), -1, 0, true);
		TestRolls.on(state).block("pushback");
		block("a", "d", PlayerAction.BLOCK);
		chooseBlock();
		push("d", 9, 7);
		assertPaused(DialogSkillUseParameter.class);
		use(skill, false, "d");
		assertRunning(DialogFollowupChoiceParameter.class);
	}

	@Test
	public void resumesForFollowUpAfterDeclinedFend() {
		followUpAfterDeclined("Fend");
	}

	@Test
	public void resumesForFollowUpAfterDeclinedTaunt() {
		followUpAfterDeclined("Taunt");
	}

	@Test
	public void resumesForSteadyFootingAfterDivingTackle() {
		setUpGame(attacker("Steady Footing"), defender("Diving Tackle"), -1, 0, true);
		TestRolls.on(state).general(3);
		moveAway();
		assertPaused(DialogPlayerChoiceParameter.class);
		StepEngine.respond(state, Commands.playerChoice(PlayerChoiceMode.DIVING_TACKLE, game.getPlayerById("d")));
		assertRunning(DialogSkillUseParameter.class);
	}

	@Test
	public void resumesForSteadyFootingAfterArmBar() {
		setUpGame(attacker("Steady Footing"),
			t -> t.player("d", pl(8, 7, 3, "Arm Bar")).player("e", pl(8, 8, 3, "Arm Bar")), -1, 0, true);
		TestRolls.on(state).general(1);
		moveAway();
		assertPaused(DialogPlayerChoiceParameter.class);
		StepEngine.respond(state, Commands.playerChoice(PlayerChoiceMode.ARM_BAR, game.getPlayerById("d")));
		assertRunning(DialogSkillUseParameter.class);
	}

	private void safePairOfHands(boolean carrierHome, boolean homePlaying) {
		boolean ownTurn = carrierHome == homePlaying;
		Consumer<GameStateBuilder.TeamDef> home = t -> t.player("h", carrierHome ? pl(7, 7, 3, "Safe Pair Of Hands") : pl(7, 7, 3));
		Consumer<GameStateBuilder.TeamDef> away = t -> t.player("w", carrierHome ? pl(8, 7, 3) : pl(8, 7, 3, "Safe Pair Of Hands"));
		setUpGame(home, away, carrierHome ? 7 : 8, 7, homePlaying);
		TestRolls.on(state).block(ownTurn ? "skull" : "pow").armor(1, 1);
		block(homePlaying ? "h" : "w", homePlaying ? "w" : "h", PlayerAction.BLOCK);
		chooseBlock();
		String carrier = carrierHome ? "h" : "w";
		if (!ownTurn) {
			Pushback pushback = new Pushback(carrier, new FieldCoordinate(carrierHome ? 6 : 9, 7));
			StepEngine.respond(state, Commands.pushback(homePlaying ? pushback : pushback.transform()));
			if (!(game.getDialogParameter() instanceof DialogFollowupChoiceParameter)) {
				StepEngine.respond(state, Commands.pushback(pushback));
			}
			StepEngine.respond(state, Commands.followup(false));
		}
		assertDialog(DialogSkillUseParameter.class);
		assertSafePairClock(ownTurn);
		use("Safe Pair Of Hands", true, carrier);
		assertEquals(TurnMode.SAFE_PAIR_OF_HANDS, game.getTurnMode());
		assertSafePairClock(ownTurn);
		FieldCoordinate target = game.getFieldModel().getMoveSquares()[0].getCoordinate();
		StepEngine.respond(state, new ClientCommandFieldCoordinate(target));
		if (game.getTurnMode() == TurnMode.SAFE_PAIR_OF_HANDS) {
			StepEngine.respond(state, new ClientCommandFieldCoordinate(target.transform()));
		}
		assertEquals(TurnMode.REGULAR, game.getTurnMode());
		if (!ownTurn) {
			assertEquals(homePlaying, game.isHomePlaying());
		}
		assertRunning();
	}

	private void assertSafePairClock(boolean ownTurn) {
		if (ownTurn) {
			assertRunning();
		} else {
			assertPaused();
		}
		assertFalse(game.isWaitingForOpponent());
	}

	@Test
	public void safePairOfHandsOfTheActiveHomeCoach() {
		safePairOfHands(true, true);
	}

	@Test
	public void safePairOfHandsOfTheActiveAwayCoach() {
		safePairOfHands(false, false);
	}

	@Test
	public void safePairOfHandsOfTheOpposingHomeCoach() {
		safePairOfHands(true, false);
	}

	@Test
	public void safePairOfHandsOfTheOpposingAwayCoach() {
		safePairOfHands(false, true);
	}

	@Test
	public void pausesForRegenerationInducementOfTheOpponent() {
		setUpGame(attacker(), defender("Regeneration"), -1, 0, true);
		inducement(game.getTurnDataAway(), Usage.REGENERATION);
		// a casualty takes two dice, the last one is the failed regeneration
		TestRolls.on(state).block("pow").armor(6, 6).injury(6, 6).casualty(1).general(1, 1);
		knockDownDefender();
		assertPaused(DialogUseInducementParameter.class);
	}

	@Test
	public void doesNotChargeTheTricksterMoveToTheActiveCoach() {
		setUpGame(attacker(), defender("Trickster"), -1, 0, true);
		TestRolls.on(state).block("pushback");
		block("a", "d", PlayerAction.BLOCK);
		assertPaused(DialogSkillUseParameter.class);
		use("Trickster", true, "d");
		assertEquals(TurnMode.TRICKSTER, game.getTurnMode());
		assertPaused();
		StepEngine.respond(state, new ClientCommandFieldCoordinate(new FieldCoordinate(7, 8).transform()));
		assertRunning(DialogBlockRollPropertiesParameter.class);
	}

	@Test
	public void pausesForOnTheBallMovesOfTheOpponent() {
		setUpGame(t -> t.player("t", pl(7, 7, 3)).player("r", pl(11, 7, 3)), t -> t.player("d", pl(10, 9, 3, "On the Ball")), 7, 7, true);
		StepEngine.start(state);
		StepEngine.respond(state, Commands.selectPlayer("t", PlayerAction.PASS_MOVE));
		StepEngine.respond(state, Commands.pass("t", new FieldCoordinate(11, 7)));
		assertEquals(TurnMode.PASS_BLOCK, game.getTurnMode());
		assertPaused();
		assertFalse(game.isWaitingForOpponent(), "the pass blocking coach is the acting one");
		TestRolls.on(state).general(6, 6);
		StepEngine.respond(state, Commands.endTurn(TurnMode.PASS_BLOCK));
		assertNotEquals(TurnMode.PASS_BLOCK, game.getTurnMode());
		assertRunning();
	}

	@Test
	public void runsForOnTheBallMovesDuringDumpOff() {
		setUpGame(t -> t.player("a", pl(7, 7, 3)).player("b", pl(10, 9, 3, "On the Ball")),
			t -> t.player("d", pl(8, 7, 3, "Dump-Off")).player("r", pl(11, 7, 3)), 8, 7, true);
		block("a", "d", PlayerAction.BLOCK);
		assertPaused(DialogSkillUseParameter.class);
		use("Dump-Off", true, "d");
		assertPaused();
		StepEngine.respond(state, Commands.pass("d", new FieldCoordinate(11, 7)));
		assertEquals(TurnMode.DUMP_OFF_PASS_BLOCK, game.getTurnMode());
		assertRunning();
		TestRolls.on(state).general(6, 6).block("pushback");
		StepEngine.respond(state, Commands.endTurn(TurnMode.DUMP_OFF_PASS_BLOCK));
		assertRunning(DialogBlockRollPropertiesParameter.class);
	}

	@Test
	public void pausesForPickMeUpOfTheOpponent() {
		setUpGame(attacker(), t -> t.player("d", pl(15, 7, 3, "Pick-me-up"))
			.player("e", p -> p.at(16, 7).stats(6, 3, 3, 4, 8).state(new PlayerState(PlayerState.PRONE))), -1, 0, true);
		StepEngine.start(state);
		StepEngine.respond(state, Commands.endTurn(TurnMode.REGULAR));
		assertPaused(DialogPlayerChoiceParameter.class);
	}

	@Test
	public void pausedTimeIsNotLostInOtherTurnModes() {
		setUpGame(attacker(), defender(), -1, 0, true);
		TurnClockService service = new TurnClockService();
		state.setTurnTimeStarted(System.currentTimeMillis() - 60000);
		game.setTurnMode(TurnMode.DUMP_OFF_PASS_BLOCK);
		service.pause(state);
		assertTrue(game.getTurnTime() >= 60000);
		service.resume(state);
		assertTrue(System.currentTimeMillis() - state.getTurnTimeStarted() >= 60000);
	}

	@Test
	public void doesNotStartOutsideOfTurns() {
		setUpGame(attacker(), defender(), -1, 0, true);
		state.setTurnTimeStarted(0);
		game.setTurnMode(TurnMode.KICKOFF);
		new TurnClockService().resume(state);
		assertEquals(0, state.getTurnTimeStarted());
	}

	@Test
	public void movedStepsStillLoadFromSavedGames() {
		for (String rules : new String[]{"BB2020", "BB2025"}) {
			GameState gameState = newState(rules);
			for (StepId id : new StepId[]{StepId.DOUBLE_STRENGTH, StepId.PICK_ME_UP}) {
				IStep step = gameState.getStepFactory().create(id, null, null);
				assertTrue(step.getClass().getName().contains(rules.toLowerCase()));
				assertSame(step.getClass(), gameState.getStepFactory().forJsonValue(gameState.getGame().getRules(), step.toJsonValue()).getClass());
			}
		}
	}

	private GameState newState(String rules) {
		return new GameStateBuilder(testServer.getGameState()).withRule(rules).withTeam(true, attacker())
			.withTeam(false, defender()).build();
	}
}
