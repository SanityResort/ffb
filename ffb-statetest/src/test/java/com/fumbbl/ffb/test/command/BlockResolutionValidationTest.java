package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.CommonProperty;
import com.fumbbl.ffb.CommonPropertyValue;
import com.fumbbl.ffb.Direction;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.Pushback;
import com.fumbbl.ffb.PushbackSquare;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogFollowupChoiceParameter;
import com.fumbbl.ffb.dialog.DialogPickUpChoiceParameter;
import com.fumbbl.ffb.dialog.DialogPileDriverParameter;
import com.fumbbl.ffb.net.commands.ClientCommandFieldCoordinate;
import com.fumbbl.ffb.net.commands.ClientCommandPickUpChoice;
import com.fumbbl.ffb.net.commands.ClientCommandPileDriver;
import com.fumbbl.ffb.net.commands.ClientCommandPushback;
import com.fumbbl.ffb.net.commands.ClientCommandTargetSelected;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.report.ReportId;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.bb2025.shared.StepDropFallingPlayers;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.TestRolls;
import com.eclipsesource.json.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Commands sent between the selection of the block result and the end of the block.
 */
class BlockResolutionValidationTest extends BlockCommandTestBase {

	private static final String SABOTEUR_ROLLED = "saboteurRolledAttacker";
	private static final int STRENGTH = 3;
	private static final FieldCoordinate BEHIND_DEFENDER = new FieldCoordinate(9, 7);
	private static final FieldCoordinate FAR_AWAY = new FieldCoordinate(20, 7);

	// pushback

	@Test
	void onlyTheActiveCoachSelectsOneOfThePushbackSquares() throws Exception {
		setUp(STRENGTH, skills());
		pushDefender();

		defenderIsIgnored(push(DEFENDER, BEHIND_DEFENDER.transform()));
		attackerIsIgnored(push(DEFENDER, FAR_AWAY));
		attackerIsIgnored(push(DEFENDER, new FieldCoordinate(7, 8)));
		attackerIsIgnored(new ClientCommandPushback(new Pushback(DEFENDER, null)));

		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertEquals(BEHIND_DEFENDER, square(DEFENDER));
		assertStep(StepId.FOLLOWUP);
	}

	@Test
	void pushedPlayerIsNotTakenFromTheCommand() throws Exception {
		setUp(STRENGTH, skills());
		pushDefender();

		attacker(push(OTHER_DEFENDER, BEHIND_DEFENDER));

		assertEquals(BEHIND_DEFENDER, square(DEFENDER));
		assertEquals(OTHER_DEFENDER_SQUARE, square(OTHER_DEFENDER));
	}

	@Test
	void chainPushMovesBothPlayers() throws Exception {
		setUp(STRENGTH, skills());
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(OTHER_DEFENDER), BEHIND_DEFENDER);
		block("pushback");
		attacker(Commands.blockChoice(0));
		// with the free squares taken the defender is pushed into their team-mate
		game.getFieldModel().clearPushbackSquares();
		game.getFieldModel().add(new PushbackSquare(BEHIND_DEFENDER, Direction.EAST, true));

		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertEquals(DEFENDER_SQUARE, square(DEFENDER));
		attacker(push(OTHER_DEFENDER, new FieldCoordinate(10, 7)));

		assertEquals(BEHIND_DEFENDER, square(DEFENDER));
		assertEquals(new FieldCoordinate(10, 7), square(OTHER_DEFENDER));
	}

	@Test
	void squareCanNotBeSelectedBeforeTheOpponentDecidedAboutStandFirm() throws Exception {
		setUp(STRENGTH, skills(), "Stand Firm");
		pushDefender();
		assertAsked(DEFENDER, "Stand Firm");

		attackerIsIgnored(push(DEFENDER, BEHIND_DEFENDER));
		attackerIsIgnored(useSkill("Stand Firm", false, DEFENDER));
		defenderIsIgnored(useSkill("Stand Firm", false, OTHER_DEFENDER));

		defender(useSkill("Stand Firm", false, DEFENDER));
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertEquals(BEHIND_DEFENDER, square(DEFENDER));
	}

	@Test
	void sidestepSquareIsSelectedByTheOpponent() throws Exception {
		setUp(STRENGTH, skills(), "Sidestep");
		pushDefender();
		assertAsked(DEFENDER, "Sidestep");
		attackerIsIgnored(useSkill("Sidestep", false, DEFENDER));
		defender(useSkill("Sidestep", true, DEFENDER));
		FieldCoordinate sidestepSquare = new FieldCoordinate(8, 6);

		attackerIsIgnored(push(DEFENDER, sidestepSquare));
		defenderIsIgnored(push(DEFENDER, FAR_AWAY.transform()));

		defender(push(DEFENDER, sidestepSquare.transform()));
		assertEquals(sidestepSquare, square(DEFENDER));
	}

	// follow up

	@Test
	void onlyTheActiveCoachDecidesToFollowUp() throws Exception {
		setUp(STRENGTH, skills());
		pushDefender();
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertTrue(game.getDialogParameter() instanceof DialogFollowupChoiceParameter);

		defenderIsIgnored(Commands.followup(true));
		defenderIsIgnored(useSkill("Fend", true, DEFENDER));

		attacker(Commands.followup(true));
		assertEquals(DEFENDER_SQUARE, square(ATTACKER));
	}

	@Test
	void attackerCanNotFollowUpBeforeTheOpponentDecidedAboutFend() throws Exception {
		setUp(STRENGTH, skills(), "Fend");
		pushDefender();
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertAsked(DEFENDER, "Fend");

		attackerIsIgnored(Commands.followup(true));
		attackerIsIgnored(useSkill("Fend", false, DEFENDER));

		defender(useSkill("Fend", true, DEFENDER));
		assertEquals(ATTACKER_SQUARE, square(ATTACKER));
	}

	@Test
	void onlyTheOpponentDecidesAboutTaunt() throws Exception {
		setUp(STRENGTH, skills(), "Taunt");
		pushDefender();
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertAsked(DEFENDER, "Taunt");

		attackerIsIgnored(useSkill("Taunt", false, DEFENDER));

		defender(useSkill("Taunt", true, DEFENDER));
		assertEquals(DEFENDER_SQUARE, square(ATTACKER));
	}

	// hit and run

	@Test
	void hitAndRunIsLimitedToFreeSquaresSelectedByTheActiveCoach() throws Exception {
		setUp(STRENGTH, skills("Hit And Run"));
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(OTHER_DEFENDER), FAR_AWAY);
		pushDefender();
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		attacker(Commands.followup(false));
		assertAsked(ATTACKER, "Hit And Run");
		defenderIsIgnored(useSkill("Hit And Run", false, ATTACKER));
		attacker(useSkill("Hit And Run", true, ATTACKER));
		assertStep(StepId.HIT_AND_RUN);
		FieldCoordinate freeSquare = new FieldCoordinate(6, 7);

		defenderIsIgnored(new ClientCommandFieldCoordinate(freeSquare.transform()));
		attackerIsIgnored(new ClientCommandFieldCoordinate(new FieldCoordinate(2, 2)));
		attackerIsIgnored(new ClientCommandFieldCoordinate(new FieldCoordinate(8, 7)));

		attacker(new ClientCommandFieldCoordinate(freeSquare));
		assertEquals(freeSquare, square(ATTACKER));
	}

	// trickster

	@Test
	void tricksterIsControlledByTheCoachOfThePlayer() throws Exception {
		setUp(STRENGTH, skills(), "Trickster");
		FieldCoordinate target = new FieldCoordinate(6, 7);
		block("pushback");
		assertAsked(DEFENDER, "Trickster");

		attackerIsIgnored(useSkill("Trickster", false, DEFENDER));
		defenderIsIgnored(new ClientCommandFieldCoordinate(target.transform()));
		attackerIsIgnored(Commands.endTurn(TurnMode.TRICKSTER));
		defenderIsIgnored(Commands.endTurn(TurnMode.TRICKSTER));
		attackerIsIgnored(new ClientCommandPickUpChoice(true));
		assertTrue(game.isHomePlaying());

		defender(useSkill("Trickster", true, DEFENDER));
		assertEquals(TurnMode.TRICKSTER, game.getTurnMode());
		defenderIsIgnored(useSkill("Trickster", false, DEFENDER));
		attackerIsIgnored(new ClientCommandFieldCoordinate(target));
		attackerIsIgnored(Commands.endTurn(TurnMode.TRICKSTER));
		defenderIsIgnored(new ClientCommandFieldCoordinate(FAR_AWAY.transform()));

		defender(new ClientCommandFieldCoordinate(target.transform()));
		assertEquals(target, square(DEFENDER));
		assertTrue(game.isHomePlaying());
		assertEquals(TurnMode.REGULAR, game.getTurnMode());
		assertStep(StepId.BLOCK_ROLL);
	}

	@Test
	void coachCanStayWhereTheyAreAfterChoosingTrickster() throws Exception {
		setUp(STRENGTH, skills(), "Trickster");
		block("pushback");
		defender(useSkill("Trickster", true, DEFENDER));

		defender(Commands.endTurn(TurnMode.TRICKSTER));

		assertEquals(DEFENDER_SQUARE, square(DEFENDER));
		assertTrue(game.isHomePlaying());
		assertStep(StepId.BLOCK_ROLL);
	}

	@Test
	void onlyTheCoachOfTheTricksterPlayerDecidesAboutTheBall() throws Exception {
		setUp(STRENGTH, skills(), "Trickster");
		FieldCoordinate target = new FieldCoordinate(6, 7);
		game.getFieldModel().setBallCoordinate(target);
		game.getFieldModel().setBallMoving(true);
		block("pushback");
		defender(useSkill("Trickster", true, DEFENDER));
		defender(new ClientCommandFieldCoordinate(target.transform()));
		assertTrue(game.getDialogParameter() instanceof DialogPickUpChoiceParameter);

		attackerIsIgnored(new ClientCommandPickUpChoice(false));
		attackerIsIgnored(Commands.blockChoice(0));
		defenderIsIgnored(new ClientCommandFieldCoordinate(target.transform()));

		TestRolls.on(state).general(6);
		defender(new ClientCommandPickUpChoice(true));
		assertFalse(game.getFieldModel().isBallMoving());
		assertEquals(target, game.getFieldModel().getBallCoordinate());
		assertTrue(game.isHomePlaying());
	}

	// pile driver

	@Test
	void pileDriverOnlyTargetsAPlayerKnockedDownByTheBlock() throws Exception {
		setUp(STRENGTH, skills("Pile Driver"));
		block("pow");
		attacker(Commands.blockChoice(0));
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		TestRolls.on(state).armor(1, 1);
		attackerIsIgnored(new ClientCommandPileDriver(DEFENDER));
		attacker(Commands.followup(true));
		assertTrue(game.getDialogParameter() instanceof DialogPileDriverParameter);

		defenderIsIgnored(new ClientCommandPileDriver(DEFENDER));
		attackerIsIgnored(new ClientCommandPileDriver(OTHER_DEFENDER));
		attackerIsIgnored(new ClientCommandPileDriver(ATTACKER));
		attackerIsIgnored(useSkill("Hit And Run", true, ATTACKER));

		TestRolls.on(state).armor(1, 2);
		attacker(new ClientCommandPileDriver(DEFENDER));
		assertEquals(1, game.getGameResult().getPlayerResult(game.getPlayerById(ATTACKER)).getFouls());
	}

	@Test
	void pileDriverCanBeDeclined() throws Exception {
		setUp(STRENGTH, skills("Pile Driver"));
		block("pow");
		attacker(Commands.blockChoice(0));
		TestRolls.on(state).armor(1, 1);
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		attacker(Commands.followup(true));

		attacker(new ClientCommandPileDriver(null));

		assertFalse(game.getDialogParameter() instanceof DialogPileDriverParameter);
		assertEquals(0, game.getGameResult().getPlayerResult(game.getPlayerById(ATTACKER)).getFouls());
	}

	// saboteur

	@Test
	void failedSaboteurRollOfTheAttackerIsNotRepeated() throws Exception {
		setUp(STRENGTH, skills("Saboteur"), "Saboteur");
		block("bothdown");
		attacker(Commands.blockChoice(0));
		assertAsked(ATTACKER, "Saboteur");
		defenderIsIgnored(useSkill("Saboteur", false, ATTACKER));
		TestRolls.on(state).general(1);
		attacker(useSkill("Saboteur", true, ATTACKER));
		assertAsked(DEFENDER, "Saboteur");
		attackerIsIgnored(useSkill("Saboteur", false, DEFENDER));

		assertTrue(savedStep().get(SABOTEUR_ROLLED).asBoolean());
		// older saves do not know whether the roll was made
		JsonObject olderSave = savedStep();
		olderSave.remove(SABOTEUR_ROLLED);
		IStep restored = new StepDropFallingPlayers(state).initFrom(game.getRules(), olderSave);
		assertFalse(restored.toJsonValue().get(SABOTEUR_ROLLED).asBoolean());

		// if the roll was repeated this would be used by it and the sabotage succeed
		TestRolls.on(state).general(6);
		TestRolls.on(state).armor(1, 1).armor(1, 1);
		defender(useSkill("Saboteur", false, DEFENDER));

		assertEquals(1, reports(ReportId.SABOTEUR_ROLL));
	}

	// skills answered through the base class

	@Test
	void opponentCanNotAnswerForJuggernaut() throws Exception {
		setUp(STRENGTH, skills("Juggernaut"));
		attacker(Commands.selectPlayer(ATTACKER, PlayerAction.BLITZ_MOVE));
		attacker(new ClientCommandTargetSelected(DEFENDER));
		TestRolls.on(state).block("bothdown");
		attacker(Commands.block(ATTACKER, DEFENDER));
		attacker(Commands.blockChoice(0));
		assertAsked(ATTACKER, "Juggernaut");

		defenderIsIgnored(useSkill("Juggernaut", false, ATTACKER));

		attacker(useSkill("Juggernaut", true, ATTACKER));
		assertStep(StepId.PUSHBACK);
	}

	@Test
	void attackerCanNotAnswerForDumpOff() throws Exception {
		setUp(STRENGTH, skills(), "Dump-Off");
		game.getFieldModel().setBallCoordinate(DEFENDER_SQUARE);
		game.getFieldModel().setBallMoving(false);
		block("pushback");
		assertAsked(DEFENDER, "Dump-Off");

		attackerIsIgnored(useSkill("Dump-Off", false, DEFENDER));

		defender(useSkill("Dump-Off", false, DEFENDER));
		assertStep(StepId.BLOCK_ROLL);
	}

	@Test
	void failedDauntlessRollIsNotRepeatedByTheSkillItself() throws Exception {
		setUp(2, skills("Dauntless", "Pro"));
		attacker(Commands.selectPlayer(ATTACKER, PlayerAction.BLOCK));
		TestRolls.on(state).general(1);
		attacker(Commands.block(ATTACKER, DEFENDER));
		assertStep(StepId.DAUNTLESS);

		attackerIsIgnored(useSkill("Dauntless", true, ATTACKER));
		defenderIsIgnored(useSkill("Dauntless", true, ATTACKER));
	}

	@Test
	void attackerCanNotAnswerForDodge() throws Exception {
		setUp(STRENGTH, skills(), "Dodge");
		state.setGameplaySetting(false, CommonProperty.SETTING_DODGE_BLOCK, CommonPropertyValue.SETTING_DODGE_BLOCK_ALWAYS);
		block("stumble");
		attacker(Commands.blockChoice(0));
		assertAsked(DEFENDER, "Dodge");

		attackerIsIgnored(useSkill("Dodge", false, DEFENDER));

		defender(useSkill("Dodge", true, DEFENDER));
		attacker(push(DEFENDER, BEHIND_DEFENDER));
		assertFalse(playerState(DEFENDER).isProneOrStunned());
	}

	private JsonObject savedStep() {
		return JsonObject.readFrom(state.getCurrentStep().toJsonValue().toString());
	}

	private void pushDefender() {
		block("pushback");
		attacker(Commands.blockChoice(0));
		assertStep(StepId.PUSHBACK);
	}

	private ClientCommandPushback push(String playerId, FieldCoordinate coordinate) {
		return Commands.pushback(new Pushback(playerId, coordinate));
	}

	private long reports(ReportId reportId) {
		return Arrays.stream(state.getGameLog().getServerCommands())
			.filter(command -> command instanceof ServerCommandModelSync)
			.flatMap(command -> Arrays.stream(((ServerCommandModelSync) command).getReportList().getReports()))
			.filter(report -> report.getId() == reportId)
			.count();
	}
}
