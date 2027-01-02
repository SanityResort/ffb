package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.model.BlockKind;
import com.fumbbl.ffb.model.BlockTarget;
import com.fumbbl.ffb.model.TargetSelectionState;
import com.fumbbl.ffb.net.commands.ClientCommandBlock;
import com.fumbbl.ffb.server.util.ServerUtilBlock;
import com.fumbbl.ffb.server.util.bb2025.BlockTargetService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockTargetServiceTest extends PlayerActionTestBase {

	private final BlockTargetService service = new BlockTargetService();

	@Test
	void blockRequiresAnAdjacentStandingOpponent() {
		for (PlayerAction action : Arrays.asList(PlayerAction.BLOCK, PlayerAction.BLITZ, PlayerAction.BLITZ_MOVE,
			PlayerAction.STAB, PlayerAction.CHAINSAW, PlayerAction.MULTIPLE_BLOCK)) {
			act(action);
			assertTrue(service.isValidTarget(game, OPPONENT), action.getName());
			for (String target : Arrays.asList(PRONE_OPPONENT, FAR_OPPONENT, TEAM_MATE, ACTOR, UNKNOWN, null)) {
				assertFalse(service.isValidTarget(game, target), action.getName() + " " + target);
			}
		}
	}

	@Test
	void otherActionsDoNotAllowABlock() {
		assertFalse(service.isValidTarget(game, OPPONENT));
		for (PlayerAction action : Arrays.asList(null, PlayerAction.MOVE, PlayerAction.PASS_MOVE, PlayerAction.FOUL_MOVE,
			PlayerAction.GAZE_MOVE)) {
			act(action);
			assertFalse(service.isValidTarget(game, OPPONENT), String.valueOf(action));
		}
	}

	@Test
	void blitzingPlayerBlocksOnlyOnce() {
		act(PlayerAction.BLITZ_MOVE);
		game.getActingPlayer().setHasBlocked(true);

		assertFalse(service.isValidTarget(game, OPPONENT));
	}

	@Test
	void kickEmRequiresADownedOpponent() {
		for (PlayerAction action : Arrays.asList(PlayerAction.KICK_EM_BLOCK, PlayerAction.KICK_EM_BLITZ)) {
			act(action);
			assertTrue(service.isValidTarget(game, PRONE_OPPONENT));
			assertFalse(service.isValidTarget(game, OPPONENT));
		}
	}

	@Test
	void viciousVinesRequireATargetExactlyTwoSquaresAway() {
		act(PlayerAction.VICIOUS_VINES);
		assertFalse(service.isValidTarget(game, OPPONENT));

		place(OPPONENT, 9, 7);
		assertTrue(service.isValidTarget(game, OPPONENT));
		place(OPPONENT, 10, 7);
		assertFalse(service.isValidTarget(game, OPPONENT));
	}

	@Test
	void opponentIsOnlyChompedOnce() {
		act(PlayerAction.CHOMP);
		assertTrue(service.isValidTarget(game, OPPONENT));

		game.getFieldModel().addChomp(player(ACTOR), player(OPPONENT));
		assertFalse(service.isValidTarget(game, OPPONENT));
		assertTrue(service.isValidTarget(game, OTHER_OPPONENT));
	}

	@Test
	void maximumCarnageRequiresADifferentOpponent() {
		act(PlayerAction.MAXIMUM_CARNAGE);
		game.setLastDefenderId(OPPONENT);

		assertFalse(service.isValidTarget(game, OPPONENT));
		assertTrue(service.isValidTarget(game, OTHER_OPPONENT));
	}

	@Test
	void ballAndChainPlayerMayBlockTeamMatesUnlessSquigRageForcesTheBlock() {
		give(ACTOR, "Ball and Chain");
		act(PlayerAction.BLOCK);
		assertTrue(service.isValidTarget(game, TEAM_MATE));
		assertFalse(service.isValidTarget(game, FAR_TEAM_MATE));

		give(ACTOR, "Squig Rage");
		game.getActingPlayer().markSkillUsed(skill("Squig Rage"));
		game.getActingPlayer().setMustCompleteAction(true);
		assertFalse(service.isValidTarget(game, TEAM_MATE));
		assertTrue(service.isValidTarget(game, OPPONENT));
	}

	@Test
	void kindOfAttackRequiresTheMatchingSkill() {
		assertFalse(service.canUseAttack(game, attack(false, false, false, false, false)));
		act(PlayerAction.BLOCK);
		assertTrue(service.canUseAttack(game, attack(false, false, false, false, false)));

		assertSkillRequired("Stab", attack(true, false, false, false, false));
		assertSkillRequired("Chainsaw", attack(false, true, false, false, false));
		assertSkillRequired("Projectile Vomit", attack(false, false, true, false, false));
		assertSkillRequired("Breathe Fire", attack(false, false, false, true, false));
		assertSkillRequired("Monstrous Mouth", attack(false, false, false, false, true));
	}

	private void assertSkillRequired(String skillName, ClientCommandBlock command) {
		assertFalse(service.canUseAttack(game, command), skillName);
		give(ACTOR, skillName);
		assertTrue(service.canUseAttack(game, command), skillName);
	}

	private ClientCommandBlock attack(boolean stab, boolean chainsaw, boolean vomit, boolean fire, boolean chomp) {
		return new ClientCommandBlock(ACTOR, OPPONENT, stab, chainsaw, vomit, fire, chomp);
	}

	@Test
	void blockDieIsOnlyAddedIfItMakesADifference() {
		act(PlayerAction.BLITZ_MOVE);
		assertFalse(service.canAddBlockDie(game));
		game.getFieldModel().setTargetSelectionState(new TargetSelectionState(OPPONENT).select());
		assertFalse(service.canAddBlockDie(game));

		place(OTHER_OPPONENT, 20, 9);
		assertBlockDie(3, true);
		assertBlockDie(4, true);
		assertBlockDie(7, false);
		give(OPPONENT, "Trickster");
		assertBlockDie(7, true);
		assertBlockDie(2, false);
	}

	private void assertBlockDie(int strength, boolean expected) {
		player(ACTOR).setStrength(strength);
		game.getActingPlayer().setStrength(strength);
		ServerUtilBlock.updateDiceDecorations(gameState);
		assertEquals(expected, service.canAddBlockDie(game), "strength " + strength);
	}

	@Test
	void blockDieIsNotAddedForADistantTarget() {
		act(PlayerAction.BLITZ_MOVE);
		game.getFieldModel().setTargetSelectionState(new TargetSelectionState(FAR_OPPONENT).select());
		ServerUtilBlock.updateDiceDecorations(gameState);

		assertFalse(service.canAddBlockDie(game));
	}

	@Test
	void multipleBlockTargetRequiresSkillActionAndAdjacency() {
		act(PlayerAction.MULTIPLE_BLOCK);
		assertFalse(service.isValidMultipleBlockTarget(game, OPPONENT));

		give(ACTOR, "Multiple Block");
		assertTrue(service.isValidMultipleBlockTarget(game, OPPONENT));
		for (String target : Arrays.asList(PRONE_OPPONENT, FAR_OPPONENT, TEAM_MATE, ACTOR, UNKNOWN, null)) {
			assertFalse(service.isValidMultipleBlockTarget(game, target), target);
		}

		act(PlayerAction.BLOCK);
		assertFalse(service.isValidMultipleBlockTarget(game, OPPONENT));
		act(PlayerAction.MULTIPLE_BLOCK);
		game.getActingPlayer().setHasBlocked(true);
		assertFalse(service.isValidMultipleBlockTarget(game, OPPONENT));
	}

	@Test
	void multipleBlockRequiresExactlyTwoDifferentTargets() {
		give(ACTOR, "Multiple Block");
		act(PlayerAction.MULTIPLE_BLOCK);
		place(FAR_OPPONENT, 7, 8);

		assertTrue(service.areValidMultipleBlockTargets(game, targets(OPPONENT, OTHER_OPPONENT)));
		assertFalse(service.areValidMultipleBlockTargets(game, null));
		assertFalse(service.areValidMultipleBlockTargets(game, targets()));
		assertFalse(service.areValidMultipleBlockTargets(game, targets(OPPONENT)));
		assertFalse(service.areValidMultipleBlockTargets(game, targets(OPPONENT, OPPONENT)));
		assertFalse(service.areValidMultipleBlockTargets(game, targets(OPPONENT, PRONE_OPPONENT)));
		assertFalse(service.areValidMultipleBlockTargets(game, targets(OPPONENT, OTHER_OPPONENT, FAR_OPPONENT)));
		assertFalse(service.areValidMultipleBlockTargets(game, Arrays.asList(null, null)));
		assertFalse(service.areValidMultipleBlockTargets(game,
			Arrays.asList(new BlockTarget(OPPONENT, null, null), new BlockTarget(OTHER_OPPONENT, null, null))));
	}

	@Test
	void playerStatesOfTargetsAreTakenFromTheGame() {
		setState(OPPONENT, state(OPPONENT).changeRooted(true).changeSelectedBlockTarget(true));

		List<BlockTarget> targets = service.withActualPlayerStates(game, targets(OPPONENT));

		assertEquals(1, targets.size());
		assertEquals(OPPONENT, targets.get(0).getPlayerId());
		assertEquals(BlockKind.STAB, targets.get(0).getKind());
		assertEquals(state(OPPONENT).changeSelectedBlockTarget(false), targets.get(0).getOriginalPlayerState());
	}

	private List<BlockTarget> targets(String... playerIds) {
		return Arrays.asList(Arrays.stream(playerIds)
			.map(id -> new BlockTarget(id, BlockKind.STAB, new PlayerState(PlayerState.PRONE))).toArray(BlockTarget[]::new));
	}
}
