package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.step.StepException;
import com.fumbbl.ffb.server.step.StepFactory;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.server.step.StepParameterSet;
import com.fumbbl.ffb.server.step.bb2025.StepThrowKeg;
import com.fumbbl.ffb.server.step.bb2025.pass.StepInitPassing;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Passes whose target is already known when the step starts. Commands are covered by ActionValidationTest.
 */
class StepInitPassingTest extends PlayerActionTestBase {

	private static final FieldCoordinate CATCHER_SQUARE = new FieldCoordinate(6, 7);

	@Test
	void passToAGivenTargetIsStartedAtOnce() {
		act(PlayerAction.PASS);

		StepInitPassing step = start(CATCHER_SQUARE);

		assertEquals(StepAction.NEXT_STEP, step.getResult().getNextAction());
		assertSame(player(ACTOR), game.getThrower());
		assertEquals(PlayerAction.PASS, game.getThrowerAction());
		assertEquals(CATCHER_SQUARE, game.getPassCoordinate());
		assertTrue(game.getActingPlayer().hasPassed());
		assertTrue(game.getTurnData().isPassUsed());
	}

	@Test
	void handOverDoesNotUseThePassOfTheTurn() {
		act(PlayerAction.HAND_OVER);

		StepInitPassing step = start(CATCHER_SQUARE);

		assertEquals(StepAction.NEXT_STEP, step.getResult().getNextAction());
		assertTrue(game.getTurnData().isHandOverUsed());
		assertFalse(game.getTurnData().isPassUsed());
	}

	@Test
	void bombDoesNotUseThePassOfTheTurn() {
		act(PlayerAction.THROW_BOMB);

		assertEquals(StepAction.NEXT_STEP, start(CATCHER_SQUARE).getResult().getNextAction());
		assertTrue(game.getActingPlayer().hasPassed());
		assertFalse(game.getTurnData().isPassUsed());
	}

	@Test
	void dumpOffIsThrownByTheDefender() {
		act(PlayerAction.BLOCK);
		game.setDefenderId(OPPONENT);
		game.setDefenderAction(PlayerAction.DUMP_OFF);

		assertEquals(StepAction.NEXT_STEP, start(new FieldCoordinate(10, 7)).getResult().getNextAction());
		assertSame(player(OPPONENT), game.getThrower());
		assertEquals(PlayerAction.DUMP_OFF, game.getThrowerAction());
		assertFalse(game.getActingPlayer().hasPassed());
		assertFalse(game.getTurnData().isPassUsed());
	}

	@Test
	void stepWaitsForATargetIfNoneOrAnIllegalOneIsGiven() {
		act(PlayerAction.PASS);

		for (FieldCoordinate target : Arrays.asList(null, new FieldCoordinate(7, 15), new FieldCoordinate(-1, 7))) {
			assertEquals(StepAction.CONTINUE, start(target).getResult().getNextAction());
			assertNull(game.getPassCoordinate());
			assertNull(game.getThrower());
			assertFalse(game.getTurnData().isPassUsed());
		}
	}

	@Test
	void playerSufferingFromBloodLustDoesNotPass() {
		act(PlayerAction.PASS);
		game.getActingPlayer().setSufferingBloodLust(true);

		assertEquals(StepAction.GOTO_LABEL, start(CATCHER_SQUARE).getResult().getNextAction());
		assertFalse(game.getTurnData().isPassUsed());
	}

	@Test
	void labelIsMandatory() {
		assertThrows(StepException.class, () -> new StepInitPassing(gameState).init(new StepParameterSet()));
	}

	@Test
	void bb2025UsesItsOwnSteps() {
		StepFactory factory = new StepFactory(gameState);

		assertSame(StepInitPassing.class, factory.forStepId(StepId.INIT_PASSING).getClass());
		assertSame(StepThrowKeg.class, factory.forStepId(StepId.THROW_KEG).getClass());
	}

	private StepInitPassing start(FieldCoordinate target) {
		StepInitPassing step = new StepInitPassing(gameState);
		StepParameterSet parameters = new StepParameterSet();
		parameters.add(StepParameter.from(StepParameterKey.GOTO_LABEL_ON_END, "end"));
		parameters.add(StepParameter.from(StepParameterKey.TARGET_COORDINATE, target));
		step.init(parameters);
		step.start();
		return step;
	}
}
