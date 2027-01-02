package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerChoiceMode;
import com.fumbbl.ffb.dialog.DialogPlayerChoiceParameter;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.report.IReport;
import com.fumbbl.ffb.report.ReportId;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.step.StepCommandStatus;
import com.fumbbl.ffb.server.step.StepFactory;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.test.Commands;
import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DoubleStrengthValidationTest extends BlockCommandTestBase {

	private static final String INDOMITABLE = "Indomitable";

	@Test
	void indomitableIsNotUsedIfDeclined() throws Exception {
		IStep step = doubleStrength(DEFENDER);

		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, useSkill(INDOMITABLE, false, ATTACKER), attackingCoach));

		assertDone(step, 0);
	}

	@Test
	void onlyTheActiveCoachUsesIndomitable() throws Exception {
		IStep step = doubleStrength(DEFENDER);

		assertIgnored(step, useSkill(INDOMITABLE, true, ATTACKER), defendingCoach);
		assertIgnored(step, useSkill(INDOMITABLE, true, DEFENDER), attackingCoach);
		assertIgnored(step, choice(DEFENDER), attackingCoach);

		send(step, useSkill(INDOMITABLE, true, ATTACKER), attackingCoach);
		assertDone(step, 1);
	}

	@Test
	void onlyAnOfferedTargetCanBeSelected() throws Exception {
		IStep step = doubleStrength(DEFENDER, OTHER_DEFENDER);
		assertTrue(game.getDialogParameter() instanceof DialogPlayerChoiceParameter);

		assertIgnored(step, choice(DEFENDER), defendingCoach);
		assertIgnored(step, choice(ATTACKER), attackingCoach);
		assertIgnored(step, choice(DEFENDER, OTHER_DEFENDER), attackingCoach);
		assertIgnored(step, Commands.playerChoice(PlayerChoiceMode.FEED, game.getPlayerById(DEFENDER)), attackingCoach);
		assertIgnored(step, useSkill(INDOMITABLE, true, ATTACKER), attackingCoach);

		send(step, choice(OTHER_DEFENDER), attackingCoach);
		assertDone(step, 1);
	}

	@Test
	void selectionOfATargetCanBeDeclined() throws Exception {
		IStep step = doubleStrength(DEFENDER, OTHER_DEFENDER);

		send(step, choice(), attackingCoach);

		assertDone(step, 0);
	}

	@Test
	void eachRulesetHasItsOwnStep() throws Exception {
		assertSame(com.fumbbl.ffb.server.step.bb2025.mutliblock.StepDoubleStrength.class,
			doubleStrength(DEFENDER).getClass());

		rule = "BB2020";
		IStep step = doubleStrength(DEFENDER);
		assertSame(com.fumbbl.ffb.server.step.bb2020.multiblock.StepDoubleStrength.class, step.getClass());
		send(step, useSkill(INDOMITABLE, false, ATTACKER), attackingCoach);
		// behaviour of the older ruleset is not changed
		assertDone(step, 1);
	}

	private IStep doubleStrength(String... targetIds) throws Exception {
		setUp(3, skills(INDOMITABLE));
		attacker(Commands.selectPlayer(ATTACKER, PlayerAction.MOVE));
		IStep step = new StepFactory(state).create(StepId.DOUBLE_STRENGTH, null, null);
		for (String targetId : targetIds) {
			step.setParameter(StepParameter.from(StepParameterKey.PLAYER_ID_DAUNTLESS_SUCCESS, targetId));
		}
		step.start();
		return step;
	}

	private NetCommand choice(String... playerIds) {
		return Commands.playerChoice(PlayerChoiceMode.INDOMITABLE,
			Arrays.stream(playerIds).map(game::getPlayerById).toArray(Player[]::new));
	}

	private StepCommandStatus send(IStep step, NetCommand command, Session session) {
		return step.handleCommand(new ReceivedCommand(command, session));
	}

	private void assertIgnored(IStep step, NetCommand command, Session session) {
		Object dialog = game.getDialogParameter();
		assertEquals(StepCommandStatus.UNHANDLED_COMMAND, send(step, command, session));
		assertSame(dialog, game.getDialogParameter());
		assertEquals(0, indomitableReports(step));
	}

	private void assertDone(IStep step, int uses) {
		assertEquals(StepAction.NEXT_STEP, step.getResult().getNextAction());
		assertEquals(uses, indomitableReports(step));
	}

	private long indomitableReports(IStep step) {
		return Arrays.stream(step.getResult().getReportList().getReports()).map(IReport::getId)
			.filter(id -> id == ReportId.INDOMITABLE).count();
	}
}
