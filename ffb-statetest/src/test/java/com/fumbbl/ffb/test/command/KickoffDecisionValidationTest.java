package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogKickOffResultParameter;
import com.fumbbl.ffb.factory.SkillFactory;
import com.fumbbl.ffb.kickoff.KickoffResult;
import com.fumbbl.ffb.model.RosterPlayer;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.net.commands.ClientCommandCoinChoice;
import com.fumbbl.ffb.net.commands.ClientCommandKickOffResultChoice;
import com.fumbbl.ffb.net.commands.ClientCommandReceiveChoice;
import com.fumbbl.ffb.net.commands.ClientCommandTouchback;
import com.fumbbl.ffb.net.commands.ClientCommandUseSkill;
import com.fumbbl.ffb.option.GameOptionId;
import com.fumbbl.ffb.option.GameOptionString;
import com.fumbbl.ffb.server.step.StepFactory;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KickoffDecisionValidationTest extends KickoffCommandTestBase {

	@Test
	void touchbackGoesToAPlayerOfTheReceivingTeam() {
		startTouchback();

		assertIgnored(new ClientCommandTouchback(new FieldCoordinate(3, 1)), homeCoach);
		assertIgnored(new ClientCommandTouchback(new FieldCoordinate(5, 5)), awayCoach);
		assertIgnored(new ClientCommandTouchback(new FieldCoordinate(22, 1)), awayCoach);
		assertIgnored(new ClientCommandTouchback(null), awayCoach);

		send(new ClientCommandTouchback(new FieldCoordinate(3, 1)), awayCoach);
		assertEquals(square("away" + PLAYER), game.getFieldModel().getBallCoordinate());
		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
	}

	@Test
	void touchbackGoesToAnySquareWithoutAPlayerToReceiveIt() {
		for (int index = 0; index < SETUP.length; index++) {
			game.getFieldModel().setPlayerState(player("away" + index), new PlayerState(PlayerState.STUNNED));
		}
		startTouchback();

		assertIgnored(new ClientCommandTouchback(reserveSquare(0)), awayCoach);
		send(new ClientCommandTouchback(new FieldCoordinate(5, 5)), awayCoach);

		assertEquals(new FieldCoordinate(20, 5), game.getFieldModel().getBallCoordinate());
	}

	@Test
	void coinIsCalledByTheActiveCoach() {
		start(StepId.COIN_CHOICE);

		assertIgnored(new ClientCommandCoinChoice(true), awayCoach);
		send(new ClientCommandCoinChoice(true), homeCoach);

		assertNotEquals(StepId.COIN_CHOICE, state.getCurrentStep().getId());
	}

	@Test
	void winnerOfTheCoinTossDecidesWhoReceives() {
		start(StepId.RECEIVE_CHOICE, StepParameter.from(StepParameterKey.CHOOSING_TEAM_ID, "awayTeam"));

		assertIgnored(new ClientCommandReceiveChoice(true), homeCoach);
		send(new ClientCommandReceiveChoice(false), awayCoach);

		assertFalse(game.isHomePlaying());
	}

	@Test
	void homeTeamDecidesAfterWinningTheCoinToss() {
		start(StepId.RECEIVE_CHOICE, StepParameter.from(StepParameterKey.CHOOSING_TEAM_ID, "homeTeam"));

		assertIgnored(new ClientCommandReceiveChoice(true), awayCoach);
		send(new ClientCommandReceiveChoice(true), homeCoach);

		assertFalse(game.isHomePlaying());
	}

	@Test
	void otherRulesetsKeepTheirCoinTossSteps() throws Exception {
		assertStepPackage("bb2025");
		setUpTeams("BB2016");
		assertStepPackage("mixed");
		setUpTeams("BB2020");
		assertStepPackage("mixed");
	}

	@Test
	void kickIsUsedByTheKickingCoach() {
		assertKickIsValidated(StepId.KICKOFF_SCATTER_ROLL);
	}

	@Test
	void kickAfterTheRollIsUsedByTheKickingCoach() {
		assertKickIsValidated(StepId.KICKOFF_SCATTER_ROLL_ASK_AFTER);
	}

	@Test
	void overtimeKickoffResultIsSelectedByTheKickingCoach() {
		game.setHalf(3);
		game.getOptions().addOption(new GameOptionString(GameOptionId.OVERTIME_KICK_OFF_RESULTS).setValue("choose"));
		start(StepId.KICKOFF_RESULT_ROLL);
		assertTrue(game.getDialogParameter() instanceof DialogKickOffResultParameter);

		assertIgnored(resultChoice(com.fumbbl.ffb.kickoff.bb2025.KickoffResult.CHARGE), awayCoach);
		assertIgnored(resultChoice(com.fumbbl.ffb.kickoff.bb2025.KickoffResult.GET_THE_REF), homeCoach);
		assertIgnored(resultChoice(null), homeCoach);

		send(resultChoice(com.fumbbl.ffb.kickoff.bb2025.KickoffResult.SOLID_DEFENCE), homeCoach);
		assertNotEquals(StepId.KICKOFF_RESULT_ROLL, state.getCurrentStep().getId());
	}

	private ClientCommandKickOffResultChoice resultChoice(KickoffResult result) {
		return new ClientCommandKickOffResultChoice(result);
	}

	private void assertStepPackage(String rulesPackage) {
		for (StepId stepId : new StepId[]{StepId.COIN_CHOICE, StepId.RECEIVE_CHOICE}) {
			assertEquals("com.fumbbl.ffb.server.step." + rulesPackage + ".kickoff",
				new StepFactory(state).create(stepId, null, null).getClass().getPackage().getName());
		}
	}

	private void assertKickIsValidated(StepId stepId) {
		Skill kick = skill("Kick");
		String kickingPlayer = "home5";
		((RosterPlayer) player(kickingPlayer)).addSkill(kick);
		start(stepId, StepParameter.from(StepParameterKey.KICKOFF_START_COORDINATE, new FieldCoordinate(19, 7)));
		assertEquals(stepId, state.getCurrentStep().getId());

		assertIgnored(useSkill(kick, kickingPlayer), awayCoach);
		assertIgnored(useSkill(skill("Block"), kickingPlayer), homeCoach);
		assertIgnored(useSkill(null, kickingPlayer), homeCoach);

		send(useSkill(kick, kickingPlayer), homeCoach);
		assertNotEquals(stepId, state.getCurrentStep().getId());
	}

	private ClientCommandUseSkill useSkill(Skill skill, String playerId) {
		return new ClientCommandUseSkill(skill, true, playerId, null, false);
	}

	private Skill skill(String name) {
		return game.<SkillFactory>getFactory(FactoryType.Factory.SKILL).forName(name);
	}

	private void startTouchback() {
		start(StepId.TOUCHBACK, StepParameter.from(StepParameterKey.TOUCHBACK, true));
		assertEquals(TurnMode.TOUCHBACK, game.getTurnMode());
	}
}
