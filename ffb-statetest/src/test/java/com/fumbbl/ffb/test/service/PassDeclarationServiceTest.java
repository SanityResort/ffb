package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.server.util.bb2025.PassDeclarationService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassDeclarationServiceTest extends PlayerActionTestBase {

	private static final FieldCoordinate IN_RANGE = new FieldCoordinate(10, 10);
	private static final FieldCoordinate OUT_OF_RANGE = new FieldCoordinate(25, 7);
	private static final FieldCoordinate OFF_PITCH = new FieldCoordinate(7, 15);

	private final PassDeclarationService service = new PassDeclarationService();

	@Test
	void passActionIsDerivedFromTheDeclaredAction() {
		assertNull(service.passAction(game.getActingPlayer()));

		Map<PlayerAction, PlayerAction> expected = new EnumMap<>(PlayerAction.class);
		expected.put(PlayerAction.PASS, PlayerAction.PASS);
		expected.put(PlayerAction.PASS_MOVE, PlayerAction.PASS);
		expected.put(PlayerAction.HAIL_MARY_PASS, PlayerAction.HAIL_MARY_PASS);
		expected.put(PlayerAction.THROW_BOMB, PlayerAction.THROW_BOMB);
		expected.put(PlayerAction.HAIL_MARY_BOMB, PlayerAction.HAIL_MARY_BOMB);
		for (PlayerAction action : PlayerAction.values()) {
			act(action);
			assertEquals(expected.get(action), service.passAction(game.getActingPlayer()), action.getName());
		}
	}

	@Test
	void passRequiresTheBallAndATargetInRange() {
		act(PlayerAction.PASS);
		assertTrue(service.isPassAllowed(game, IN_RANGE));
		assertFalse(service.isPassAllowed(game, OUT_OF_RANGE));
		assertFalse(service.isPassAllowed(game, OFF_PITCH));
		assertFalse(service.isPassAllowed(game, null));

		act(PlayerAction.MOVE);
		assertFalse(service.isPassAllowed(game, IN_RANGE));

		act(PlayerAction.PASS);
		looseBall(7, 9);
		assertFalse(service.isPassAllowed(game, IN_RANGE));
	}

	@Test
	void hailMaryPassRequiresTheSkillAndTheBallButNoRange() {
		act(PlayerAction.HAIL_MARY_PASS);
		assertFalse(service.isPassAllowed(game, OUT_OF_RANGE));

		give(ACTOR, "Hail Mary Pass");
		assertTrue(service.isPassAllowed(game, OUT_OF_RANGE));
		assertFalse(service.isPassAllowed(game, OFF_PITCH));

		looseBall(7, 9);
		assertFalse(service.isPassAllowed(game, OUT_OF_RANGE));
	}

	@Test
	void bombRequiresTheSkillButNoBall() {
		looseBall(7, 9);
		act(PlayerAction.THROW_BOMB);
		assertFalse(service.isPassAllowed(game, IN_RANGE));

		give(ACTOR, "Bombardier");
		assertTrue(service.isPassAllowed(game, IN_RANGE));
		assertFalse(service.isPassAllowed(game, OUT_OF_RANGE));

		act(PlayerAction.HAIL_MARY_BOMB);
		assertFalse(service.isPassAllowed(game, OUT_OF_RANGE));
		give(ACTOR, "Hail Mary Pass");
		assertTrue(service.isPassAllowed(game, OUT_OF_RANGE));
	}

	@Test
	void caughtBombIsThrownWithoutTheSkill() {
		act(PlayerAction.THROW_BOMB);
		game.setTurnMode(TurnMode.BOMB_HOME);

		assertTrue(service.isPassAllowed(game, IN_RANGE));
	}

	@Test
	void handOverRequiresAnAdjacentCatcherWithATackleZone() {
		for (PlayerAction action : Arrays.asList(PlayerAction.HAND_OVER, PlayerAction.HAND_OVER_MOVE)) {
			act(action);
			assertTrue(service.isHandOverAllowed(game, TEAM_MATE));
			assertTrue(service.isHandOverAllowed(game, OPPONENT));
			for (String catcher : Arrays.asList(FAR_TEAM_MATE, PRONE_OPPONENT, RESERVE, ACTOR, UNKNOWN, null)) {
				assertFalse(service.isHandOverAllowed(game, catcher), catcher);
			}
		}
	}

	@Test
	void handOverRequiresTheActionAndTheBall() {
		assertFalse(service.isHandOverAllowed(game, TEAM_MATE));
		act(PlayerAction.PASS);
		assertFalse(service.isHandOverAllowed(game, TEAM_MATE));

		act(PlayerAction.HAND_OVER);
		looseBall(7, 9);
		assertFalse(service.isHandOverAllowed(game, TEAM_MATE));
	}

	@Test
	void dumpOffIsAQuickPassOfThePlayerWithTheBall() {
		act(PlayerAction.BLOCK);
		game.getFieldModel().setBallCoordinate(new FieldCoordinate(8, 7));
		assertFalse(service.isDumpOffAllowed(game, IN_RANGE));

		game.setThrowerId(OPPONENT);
		game.setThrowerAction(PlayerAction.PASS);
		assertFalse(service.isDumpOffAllowed(game, IN_RANGE));

		game.setThrowerAction(PlayerAction.DUMP_OFF);
		assertTrue(service.isDumpOffAllowed(game, new FieldCoordinate(10, 7)));
		assertFalse(service.isDumpOffAllowed(game, new FieldCoordinate(14, 7)));
		assertFalse(service.isDumpOffAllowed(game, OFF_PITCH));
		assertFalse(service.isDumpOffAllowed(game, null));

		looseBall(8, 9);
		assertFalse(service.isDumpOffAllowed(game, new FieldCoordinate(10, 7)));
	}
}
