package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.net.commands.ClientCommandActingPlayer;
import com.fumbbl.ffb.server.util.bb2025.PlayerActionChangeService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerActionChangeServiceTest extends PlayerActionTestBase {

	private final PlayerActionChangeService service = new PlayerActionChangeService();

	@Test
	void actionIsOnlyChangedToRelatedOnes() {
		give(ACTOR, "Hail Mary Pass", "Putrid Regurgitation");

		assertChanges(allChanges());
	}

	@Test
	void changesThatNeedASkillAreNotAllowedWithoutIt() {
		Map<PlayerAction, Set<PlayerAction>> expected = allChanges();
		expected.get(PlayerAction.PASS).remove(PlayerAction.HAIL_MARY_PASS);
		expected.get(PlayerAction.PASS_MOVE).remove(PlayerAction.HAIL_MARY_PASS);
		expected.get(PlayerAction.THROW_BOMB).remove(PlayerAction.HAIL_MARY_BOMB);
		expected.get(PlayerAction.PUTRID_REGURGITATION_MOVE).remove(PlayerAction.PUTRID_REGURGITATION_BLITZ);
		expected.get(PlayerAction.PUTRID_REGURGITATION_BLOCK).remove(PlayerAction.PUTRID_REGURGITATION_BLITZ);

		assertChanges(expected);
	}

	@Test
	void changesThatNeedTheBallAreNotAllowedWithoutIt() {
		give(ACTOR, "Hail Mary Pass", "Putrid Regurgitation");
		looseBall(7, 9);
		Map<PlayerAction, Set<PlayerAction>> expected = allChanges();
		expected.get(PlayerAction.PASS).remove(PlayerAction.HAIL_MARY_PASS);
		expected.get(PlayerAction.PASS_MOVE).removeAll(EnumSet.of(PlayerAction.PASS, PlayerAction.HAIL_MARY_PASS));
		expected.get(PlayerAction.HAND_OVER_MOVE).remove(PlayerAction.HAND_OVER);
		expected.get(PlayerAction.PUNT_MOVE).remove(PlayerAction.PUNT);

		assertChanges(expected);
	}

	@Test
	void hailMaryIsNotAvailableInABlizzard() {
		give(ACTOR, "Hail Mary Pass");
		game.getFieldModel().setWeather(Weather.BLIZZARD);

		assertFalse(isAllowed(PlayerAction.PASS, PlayerAction.HAIL_MARY_PASS));
		assertFalse(isAllowed(PlayerAction.THROW_BOMB, PlayerAction.HAIL_MARY_BOMB));
	}

	@Test
	void playerSufferingFromBloodLustMayMoveInstead() {
		assertFalse(isAllowed(PlayerAction.BLOCK, PlayerAction.MOVE));
		act(PlayerAction.BLOCK);
		game.getActingPlayer().setSufferingBloodLust(true);

		assertTrue(isAllowed(PlayerAction.BLOCK, PlayerAction.MOVE));
		assertTrue(isAllowed(PlayerAction.PASS, PlayerAction.MOVE));
		assertTrue(isAllowed(PlayerAction.KICK_EM_BLITZ, PlayerAction.BLITZ_MOVE));
		assertFalse(isAllowed(PlayerAction.BLOCK, PlayerAction.BLITZ_MOVE));
	}

	@Test
	void onlyTheActionOfTheActingPlayerIsChanged() {
		assertFalse(service.isAllowed(game, new ClientCommandActingPlayer(ACTOR, PlayerAction.MOVE, false)));

		act(PlayerAction.MOVE);
		assertTrue(service.isAllowed(game, new ClientCommandActingPlayer(ACTOR, PlayerAction.MOVE, true)));
		for (String playerId : Arrays.asList(TEAM_MATE, OPPONENT, UNKNOWN, null)) {
			assertFalse(service.isAllowed(game, new ClientCommandActingPlayer(playerId, PlayerAction.MOVE, false)), playerId);
		}
	}

	@Test
	void missingActionsAreNotAllowed() {
		assertFalse(isAllowed(PlayerAction.MOVE, null));
		assertFalse(isAllowed(null, PlayerAction.MOVE));
	}

	private boolean isAllowed(PlayerAction current, PlayerAction requested) {
		act(current);
		return service.isAllowed(game, new ClientCommandActingPlayer(ACTOR, requested, false));
	}

	private void assertChanges(Map<PlayerAction, Set<PlayerAction>> expected) {
		for (PlayerAction current : PlayerAction.values()) {
			for (PlayerAction requested : PlayerAction.values()) {
				boolean allowed = current == requested || expected.getOrDefault(current, Collections.emptySet()).contains(requested);
				assertEquals(allowed, isAllowed(current, requested), current.getName() + " to " + requested.getName());
			}
		}
	}

	private Map<PlayerAction, Set<PlayerAction>> allChanges() {
		Map<PlayerAction, Set<PlayerAction>> changes = new EnumMap<>(PlayerAction.class);
		changes.put(PlayerAction.GAZE, EnumSet.of(PlayerAction.MOVE));
		changes.put(PlayerAction.BLITZ, EnumSet.of(PlayerAction.BLITZ_MOVE));
		changes.put(PlayerAction.HAND_OVER_MOVE, EnumSet.of(PlayerAction.HAND_OVER));
		changes.put(PlayerAction.HAND_OVER, EnumSet.of(PlayerAction.HAND_OVER_MOVE));
		changes.put(PlayerAction.PASS_MOVE, EnumSet.of(PlayerAction.PASS, PlayerAction.HAIL_MARY_PASS));
		changes.put(PlayerAction.PASS, EnumSet.of(PlayerAction.PASS_MOVE, PlayerAction.HAIL_MARY_PASS));
		changes.put(PlayerAction.HAIL_MARY_PASS, EnumSet.of(PlayerAction.PASS, PlayerAction.PASS_MOVE));
		changes.put(PlayerAction.THROW_BOMB, EnumSet.of(PlayerAction.HAIL_MARY_BOMB));
		changes.put(PlayerAction.HAIL_MARY_BOMB, EnumSet.of(PlayerAction.THROW_BOMB));
		changes.put(PlayerAction.THROW_TEAM_MATE_MOVE, EnumSet.of(PlayerAction.THROW_TEAM_MATE));
		changes.put(PlayerAction.THROW_TEAM_MATE, EnumSet.of(PlayerAction.THROW_TEAM_MATE_MOVE));
		changes.put(PlayerAction.KICK_TEAM_MATE_MOVE, EnumSet.of(PlayerAction.KICK_TEAM_MATE));
		changes.put(PlayerAction.KICK_TEAM_MATE, EnumSet.of(PlayerAction.KICK_TEAM_MATE_MOVE));
		changes.put(PlayerAction.PUNT_MOVE, EnumSet.of(PlayerAction.PUNT));
		changes.put(PlayerAction.PUNT, EnumSet.of(PlayerAction.PUNT_MOVE));
		changes.put(PlayerAction.PUTRID_REGURGITATION_MOVE, EnumSet.of(PlayerAction.PUTRID_REGURGITATION_BLITZ));
		changes.put(PlayerAction.PUTRID_REGURGITATION_BLOCK, EnumSet.of(PlayerAction.PUTRID_REGURGITATION_BLITZ));
		changes.put(PlayerAction.PUTRID_REGURGITATION_BLITZ, EnumSet.of(PlayerAction.PUTRID_REGURGITATION_MOVE));
		return changes;
	}
}
