package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.server.util.bb2025.ActionTargetService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionTargetServiceTest extends PlayerActionTestBase {

	private final ActionTargetService service = new ActionTargetService();

	@Test
	void foulRequiresAnAdjacentDownedOpponent() {
		for (PlayerAction action : Arrays.asList(PlayerAction.FOUL, PlayerAction.FOUL_MOVE)) {
			act(action);
			assertTrue(service.canFoul(game, PRONE_OPPONENT, false));
			for (String target : Arrays.asList(OPPONENT, FAR_OPPONENT, TEAM_MATE, ACTOR, UNKNOWN, null)) {
				assertFalse(service.canFoul(game, target, false), target);
			}
		}

		setBase(PRONE_OPPONENT, PlayerState.STUNNED);
		assertTrue(service.canFoul(game, PRONE_OPPONENT, false));

		place(PRONE_OPPONENT, 9, 7);
		assertFalse(service.canFoul(game, PRONE_OPPONENT, false));
	}

	@Test
	void downedTeamMateCanNotBeFouled() {
		act(PlayerAction.FOUL);
		setBase(TEAM_MATE, PlayerState.PRONE);

		assertFalse(service.canFoul(game, TEAM_MATE, false));
	}

	@Test
	void foulRequiresTheActionAndIsOnlyMadeOnce() {
		assertFalse(service.canFoul(game, PRONE_OPPONENT, false));
		act(PlayerAction.MOVE);
		assertFalse(service.canFoul(game, PRONE_OPPONENT, false));

		act(PlayerAction.FOUL);
		game.getActingPlayer().setHasFouled(true);
		assertFalse(service.canFoul(game, PRONE_OPPONENT, false));
	}

	@Test
	void foulWithAChainsawRequiresTheSkill() {
		act(PlayerAction.FOUL);
		assertFalse(service.canFoul(game, PRONE_OPPONENT, true));

		give(ACTOR, "Chainsaw");
		assertTrue(service.canFoul(game, PRONE_OPPONENT, true));
	}

	@Test
	void gazeRequiresAnAdjacentOpponentWithATackleZone() {
		give(ACTOR, "Hypnotic Gaze");
		for (PlayerAction action : Arrays.asList(PlayerAction.GAZE, PlayerAction.GAZE_MOVE)) {
			act(action);
			assertTrue(service.canGaze(game, OPPONENT));
			for (String victim : Arrays.asList(PRONE_OPPONENT, FAR_OPPONENT, TEAM_MATE, ACTOR, UNKNOWN, null)) {
				assertFalse(service.canGaze(game, victim), victim);
			}
		}

		setState(OPPONENT, state(OPPONENT).changeHypnotized(true));
		assertFalse(service.canGaze(game, OPPONENT));
	}

	@Test
	void gazeRequiresTheActionAndTheUnusedSkill() {
		assertFalse(service.canGaze(game, OPPONENT));
		act(PlayerAction.GAZE);
		assertFalse(service.canGaze(game, OPPONENT));

		give(ACTOR, "Hypnotic Gaze");
		assertTrue(service.canGaze(game, OPPONENT));
		act(PlayerAction.MOVE);
		assertFalse(service.canGaze(game, OPPONENT));

		act(PlayerAction.GAZE);
		game.getActingPlayer().markSkillUsed(skill("Hypnotic Gaze"));
		assertFalse(service.canGaze(game, OPPONENT));
	}

	@Test
	void teamMateToThrowHasToBeAdjacentAndThrowable() {
		give(ACTOR, "Throw Team-Mate");
		give(FAR_TEAM_MATE, "Right Stuff");
		act(PlayerAction.THROW_TEAM_MATE);
		assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, false));

		give(TEAM_MATE, "Right Stuff");
		for (PlayerAction action : Arrays.asList(PlayerAction.THROW_TEAM_MATE, PlayerAction.THROW_TEAM_MATE_MOVE)) {
			act(action);
			assertTrue(service.canPickUpTeamMate(game, TEAM_MATE, false));
			assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, true));
		}
		for (String teamMate : Arrays.asList(FAR_TEAM_MATE, OPPONENT, RESERVE, ACTOR, UNKNOWN, null)) {
			assertFalse(service.canPickUpTeamMate(game, teamMate, false), teamMate);
		}
	}

	@Test
	void teamMateIsOnlyThrownWithTheSkillAndTheAction() {
		give(TEAM_MATE, "Right Stuff");
		assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, false));
		act(PlayerAction.THROW_TEAM_MATE);
		assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, false));

		give(ACTOR, "Throw Team-Mate");
		act(PlayerAction.MOVE);
		assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, false));
	}

	@Test
	void teamMateIsOnlyKickedWithTheSkillAndTheAction() {
		give(TEAM_MATE, "Right Stuff");
		act(PlayerAction.KICK_TEAM_MATE);
		assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, true));

		give(ACTOR, "Kick Team-Mate");
		for (PlayerAction action : Arrays.asList(PlayerAction.KICK_TEAM_MATE, PlayerAction.KICK_TEAM_MATE_MOVE)) {
			act(action);
			assertTrue(service.canPickUpTeamMate(game, TEAM_MATE, true));
			assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, false));
			assertFalse(service.canPickUpTeamMate(game, FAR_TEAM_MATE, true));
		}

		act(PlayerAction.THROW_TEAM_MATE);
		assertFalse(service.canPickUpTeamMate(game, TEAM_MATE, true));
	}

	@Test
	void kegIsThrownAtStandingOpponentsUpToThreeSquaresAway() {
		give(ACTOR, "Beer Barrel Bash!");
		act(PlayerAction.THROW_KEG);

		assertTrue(service.canThrowKeg(game, OPPONENT));
		for (String target : Arrays.asList(PRONE_OPPONENT, FAR_OPPONENT, TEAM_MATE, ACTOR, UNKNOWN, null)) {
			assertFalse(service.canThrowKeg(game, target), target);
		}

		place(OPPONENT, 10, 10);
		assertTrue(service.canThrowKeg(game, OPPONENT));
		place(OPPONENT, 11, 7);
		assertFalse(service.canThrowKeg(game, OPPONENT));
	}

	@Test
	void kegRequiresTheActionAndTheUnusedSkill() {
		assertFalse(service.canThrowKeg(game, OPPONENT));
		act(PlayerAction.THROW_KEG);
		assertFalse(service.canThrowKeg(game, OPPONENT));

		give(ACTOR, "Beer Barrel Bash!");
		act(PlayerAction.MOVE);
		assertFalse(service.canThrowKeg(game, OPPONENT));

		act(PlayerAction.THROW_KEG);
		game.getActingPlayer().markSkillUsed(skill("Beer Barrel Bash!"));
		assertFalse(service.canThrowKeg(game, OPPONENT));
	}

	@Test
	void blitzTargetIsAnyStandingOpponentOnThePitch() {
		assertFalse(service.canBeBlitzed(game, OPPONENT));

		act(PlayerAction.BLITZ_MOVE);
		assertTrue(service.canBeBlitzed(game, OPPONENT));
		assertTrue(service.canBeBlitzed(game, FAR_OPPONENT));
		for (String target : Arrays.asList(PRONE_OPPONENT, TEAM_MATE, ACTOR, UNKNOWN, null)) {
			assertFalse(service.canBeBlitzed(game, target), target);
		}

		place(FAR_OPPONENT, FieldCoordinate.RSV_AWAY_X, 1);
		assertFalse(service.canBeBlitzed(game, FAR_OPPONENT));
	}
}
