package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.ReRolledActions;
import com.fumbbl.ffb.SoundId;
import com.fumbbl.ffb.report.ReportId;
import com.fumbbl.ffb.server.model.DropPlayerContext;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.server.step.StepParameterSet;
import com.fumbbl.ffb.server.step.bb2025.StepThrowKeg;
import com.fumbbl.ffb.test.TestRolls;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class StepThrowKegTest extends PlayerActionTestBase {

	private static final String SKILL = "Beer Barrel Bash!";

	@BeforeEach
	void setUpThrower() {
		give(ACTOR, SKILL);
		act(PlayerAction.THROW_KEG);
	}

	@Test
	void successfulThrowHitsTheTarget() {
		TestRolls.on(gameState).general(3).armor(1, 1);

		StepThrowKeg step = start(OPPONENT);

		DropPlayerContext context = dropPlayerContext(step);
		assertEquals(OPPONENT, context.getPlayerId());
		assertFalse(context.isEndTurn());
		assertEquals(StepAction.NEXT_STEP, step.getResult().getNextAction());
		assertEquals(SoundId.EXPLODE, step.getResult().getSound());
		assertTrue(game.getActingPlayer().isSkillUsed(skill(SKILL)));
	}

	@Test
	void fumbledThrowHitsTheThrowerAndEndsTheTurn() {
		TestRolls.on(gameState).general(1).armor(1, 1);

		DropPlayerContext context = dropPlayerContext(start(OPPONENT));

		assertEquals(ACTOR, context.getPlayerId());
		assertTrue(context.isEndTurn());
	}

	@Test
	void failedThrowHitsNobody() {
		TestRolls.on(gameState).general(2);

		StepThrowKeg step = start(OPPONENT);

		assertNull(dropPlayerContext(step));
		assertTrue(step.getResult().getReportList().hasReport(ReportId.THROWN_KEG));
		assertEquals(StepAction.NEXT_STEP, step.getResult().getNextAction());
	}

	@Test
	void failedThrowCanBeReRolled() {
		game.getTurnDataHome().setReRolls(1);
		TestRolls.on(gameState).general(2);

		StepThrowKeg step = start(OPPONENT);

		assertNull(dropPlayerContext(step));
		assertEquals(StepAction.CONTINUE, step.getResult().getNextAction());
		assertSame(ReRolledActions.THROW_KEG, step.getReRolledAction());
	}

	@Test
	void illegalTargetIsNotRolledFor() {
		for (String target : Arrays.asList(PRONE_OPPONENT, FAR_OPPONENT, TEAM_MATE, UNKNOWN, null)) {
			StepThrowKeg step = start(target);

			assertNull(dropPlayerContext(step), target);
			assertFalse(step.getResult().getReportList().hasReport(ReportId.THROWN_KEG), target);
			assertEquals(StepAction.NEXT_STEP, step.getResult().getNextAction());
			assertFalse(game.getActingPlayer().isSkillUsed(skill(SKILL)));
		}
	}

	private StepThrowKeg start(String targetId) {
		StepThrowKeg step = spy(new StepThrowKeg(gameState));
		StepParameterSet parameters = new StepParameterSet();
		parameters.add(StepParameter.from(StepParameterKey.TARGET_PLAYER_ID, targetId));
		step.init(parameters);
		step.start();
		return step;
	}

	private DropPlayerContext dropPlayerContext(StepThrowKeg step) {
		ArgumentCaptor<StepParameter> captor = ArgumentCaptor.forClass(StepParameter.class);
		verify(step, atLeast(0)).publishParameter(captor.capture());
		return captor.getAllValues().stream().filter(parameter -> parameter.getKey() == StepParameterKey.DROP_PLAYER_CONTEXT)
			.map(parameter -> (DropPlayerContext) parameter.getValue()).findFirst().orElse(null);
	}
}
