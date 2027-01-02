package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.CardEffect;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.model.Keyword;
import com.fumbbl.ffb.model.RosterPosition;
import com.fumbbl.ffb.util.bb2025.PlayerActionLegalityService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerActionLegalityServiceTest extends PlayerActionTestBase {

	private final PlayerActionLegalityService service = new PlayerActionLegalityService();

	private boolean isLegal(PlayerAction action) {
		return service.isLegal(game, player(ACTOR), action);
	}

	@Test
	void playerWithoutSkillsMayOnlyDeclareRegularActions() {
		assertLegalActions(EnumSet.of(PlayerAction.MOVE, PlayerAction.BLOCK, PlayerAction.BLITZ_MOVE,
			PlayerAction.FOUL_MOVE, PlayerAction.PASS_MOVE, PlayerAction.HAND_OVER_MOVE, PlayerAction.FORGO));
	}

	@Test
	void pronePlayerMayOnlyDeclareActionsThatAllowStandingUp() {
		setBase(ACTOR, PlayerState.PRONE);
		looseBall(7, 9);

		assertLegalActions(EnumSet.of(PlayerAction.MOVE, PlayerAction.BLITZ_MOVE, PlayerAction.FOUL_MOVE,
			PlayerAction.PASS_MOVE, PlayerAction.HAND_OVER_MOVE, PlayerAction.STAND_UP));
	}

	private void assertLegalActions(Set<PlayerAction> expected) {
		for (PlayerAction action : PlayerAction.values()) {
			assertEquals(expected.contains(action), isLegal(action), action.getName());
		}
	}

	@Test
	void playerHasToBeActiveOnThePitchAndInTheActingTeam() {
		assertFalse(service.isLegal(game, null, PlayerAction.MOVE));
		assertFalse(service.isLegal(game, player(ACTOR), null));
		assertFalse(service.isLegal(game, player(OPPONENT), PlayerAction.MOVE));
		assertFalse(service.isLegal(game, player(RESERVE), PlayerAction.MOVE));

		setState(ACTOR, state(ACTOR).changeActive(false));
		assertFalse(isLegal(PlayerAction.MOVE));
	}

	@Test
	void skillActionsRequireTheSkill() {
		place(FAR_OPPONENT, 9, 7);

		assertSkillRequired(PlayerAction.STAB, "Stab");
		assertSkillRequired(PlayerAction.PROJECTILE_VOMIT, "Projectile Vomit");
		assertSkillRequired(PlayerAction.BREATHE_FIRE, "Breathe Fire");
		assertSkillRequired(PlayerAction.CHOMP, "Monstrous Mouth");
		assertSkillRequired(PlayerAction.MULTIPLE_BLOCK, "Multiple Block");
		assertSkillRequired(PlayerAction.THE_FLASHING_BLADE, "The Flashing Blade");
		assertSkillRequired(PlayerAction.VICIOUS_VINES, "Vicious Vines");
		assertSkillRequired(PlayerAction.FURIOUS_OUTPBURST, "Furious Outburst");
		assertSkillRequired(PlayerAction.CHAINSAW, "Chainsaw");
		assertSkillRequired(PlayerAction.KICK_EM_BLOCK, "Kick 'em while they're down!");
		assertSkillRequired(PlayerAction.THROW_BOMB, "Bombardier");
		assertSkillRequired(PlayerAction.ALL_YOU_CAN_EAT, "All You Can Eat");
		assertSkillRequired(PlayerAction.THROW_KEG, "Beer Barrel Bash!");
		assertSkillRequired(PlayerAction.GAZE_MOVE, "Hypnotic Gaze");
		assertSkillRequired(PlayerAction.PUNT_MOVE, "Punt");
		assertSkillRequired(PlayerAction.THEN_I_STARTED_BLASTIN, "\"Blastin' Solves Everything\"");
		assertSkillRequired(PlayerAction.SQUIG_RAGE, "Squig Rage");
	}

	private void assertSkillRequired(PlayerAction action, String skillName) {
		assertFalse(isLegal(action), action.getName());
		give(ACTOR, skillName);
		assertTrue(isLegal(action), action.getName());
	}

	@Test
	void kickEmRequiresAChainsawAndADownedOpponent() {
		give(ACTOR, "Kick 'em while they're down!");
		assertFalse(isLegal(PlayerAction.KICK_EM_BLOCK));
		assertFalse(isLegal(PlayerAction.KICK_EM_BLITZ));

		give(ACTOR, "Chainsaw");
		assertTrue(isLegal(PlayerAction.KICK_EM_BLOCK));
		assertTrue(isLegal(PlayerAction.KICK_EM_BLITZ));

		place(PRONE_OPPONENT, 20, 9);
		assertFalse(isLegal(PlayerAction.KICK_EM_BLOCK));
		assertTrue(isLegal(PlayerAction.KICK_EM_BLITZ));

		setBase(PRONE_OPPONENT, PlayerState.STANDING);
		assertFalse(isLegal(PlayerAction.KICK_EM_BLITZ));
	}

	@Test
	void blocksRequireAdjacentOpponents() {
		give(ACTOR, "Stab", "Multiple Block", "Monstrous Mouth");
		place(OTHER_OPPONENT, 20, 8);
		assertTrue(isLegal(PlayerAction.BLOCK));
		assertFalse(isLegal(PlayerAction.MULTIPLE_BLOCK));

		game.getFieldModel().addChomp(player(ACTOR), player(OPPONENT));
		assertFalse(isLegal(PlayerAction.CHOMP));

		place(OPPONENT, 20, 9);
		assertFalse(isLegal(PlayerAction.BLOCK));
		assertFalse(isLegal(PlayerAction.STAB));
	}

	@Test
	void pronePlayerOnlyBlocksWithJumpUp() {
		give(ACTOR, "Stab");
		setBase(ACTOR, PlayerState.PRONE);
		assertFalse(isLegal(PlayerAction.BLOCK));

		give(ACTOR, "Jump Up");
		assertTrue(isLegal(PlayerAction.BLOCK));
		assertFalse(isLegal(PlayerAction.STAB));
	}

	@Test
	void distanceOfRangedActionsIsLimited() {
		give(ACTOR, "Furious Outburst", "\"Blastin' Solves Everything\"");
		place(OTHER_OPPONENT, 20, 8);
		place(PRONE_OPPONENT, 20, 9);
		place(OPPONENT, 10, 7);
		assertTrue(isLegal(PlayerAction.FURIOUS_OUTPBURST));
		assertTrue(isLegal(PlayerAction.THEN_I_STARTED_BLASTIN));

		place(OPPONENT, 11, 7);
		assertFalse(isLegal(PlayerAction.FURIOUS_OUTPBURST));
		assertFalse(isLegal(PlayerAction.THEN_I_STARTED_BLASTIN));
	}

	@Test
	void foulRequiresADownedOpponent() {
		setBase(PRONE_OPPONENT, PlayerState.STANDING);

		assertFalse(isLegal(PlayerAction.FOUL_MOVE));
	}

	@Test
	void ballActionsRequireAnAvailableBall() {
		give(ACTOR, "Punt");
		game.getFieldModel().setBallCoordinate(new FieldCoordinate(6, 7));
		for (PlayerAction action : Arrays.asList(PlayerAction.PASS_MOVE, PlayerAction.HAND_OVER_MOVE, PlayerAction.PUNT_MOVE)) {
			assertFalse(isLegal(action), action.getName());
		}

		give(ACTOR, "Treacherous");
		for (PlayerAction action : Arrays.asList(PlayerAction.PASS_MOVE, PlayerAction.HAND_OVER_MOVE, PlayerAction.PUNT_MOVE)) {
			assertTrue(isLegal(action), action.getName());
		}
	}

	@Test
	void teamMateIsOnlyThrownOrKickedIfThereIsOneThatCanBe() {
		give(ACTOR, "Throw Team-Mate", "Kick Team-Mate");
		give(RESERVE, "Right Stuff");
		assertFalse(isLegal(PlayerAction.THROW_TEAM_MATE_MOVE));
		assertFalse(isLegal(PlayerAction.KICK_TEAM_MATE_MOVE));

		give(FAR_TEAM_MATE, "Right Stuff");
		assertTrue(isLegal(PlayerAction.THROW_TEAM_MATE_MOVE));
		assertTrue(isLegal(PlayerAction.KICK_TEAM_MATE_MOVE));

		setState(ACTOR, state(ACTOR).changeRooted(true));
		assertFalse(isLegal(PlayerAction.THROW_TEAM_MATE_MOVE));
		assertFalse(isLegal(PlayerAction.KICK_TEAM_MATE_MOVE));

		give(TEAM_MATE, "Right Stuff");
		assertTrue(isLegal(PlayerAction.THROW_TEAM_MATE_MOVE));
		assertTrue(isLegal(PlayerAction.KICK_TEAM_MATE_MOVE));
		setState(TEAM_MATE, state(TEAM_MATE).changeHypnotized(true));
		assertTrue(isLegal(PlayerAction.KICK_TEAM_MATE_MOVE));
	}

	@Test
	void ballIsOnlySecuredWithoutOpponentsNearby() {
		assertFalse(isLegal(PlayerAction.SECURE_THE_BALL));
		looseBall(3, 7);
		assertTrue(isLegal(PlayerAction.SECURE_THE_BALL));

		place(FAR_OPPONENT, 3, 9);
		assertFalse(isLegal(PlayerAction.SECURE_THE_BALL));
		setBase(FAR_OPPONENT, PlayerState.PRONE);
		assertTrue(isLegal(PlayerAction.SECURE_THE_BALL));
	}

	@Test
	void bigGuyDoesNotSecureTheBall() {
		looseBall(3, 7);
		RosterPosition position = new RosterPosition("bigGuy");
		position.getKeywords().add(Keyword.BIG_GUY);
		player(ACTOR).updatePosition(position, false, game.getRules(), game.getId());

		assertFalse(isLegal(PlayerAction.SECURE_THE_BALL));
	}

	@Test
	void standingUpAsABlitzRequiresASkill() {
		setBase(ACTOR, PlayerState.PRONE);
		assertSkillRequired(PlayerAction.STAND_UP_BLITZ, "Unchannelled Fury");

		setBase(ACTOR, PlayerState.STANDING);
		assertFalse(isLegal(PlayerAction.STAND_UP_BLITZ));
	}

	@Test
	void onlyAffectedPlayersRecover() {
		PlayerState healthy = state(ACTOR);
		for (PlayerState affected : Arrays.asList(healthy.changeConfused(true), healthy.changeHypnotized(true),
			healthy.changeEyeGouged(true))) {
			setState(ACTOR, affected);
			assertTrue(isLegal(PlayerAction.REMOVE_CONFUSION));
		}
	}

	@Test
	void ballAndChainPlayerMayNotDeclareRegularActions() {
		give(ACTOR, "Ball and Chain");

		for (PlayerAction action : Arrays.asList(PlayerAction.BLOCK, PlayerAction.BLITZ_MOVE, PlayerAction.FOUL_MOVE,
			PlayerAction.PASS_MOVE, PlayerAction.HAND_OVER_MOVE)) {
			assertFalse(isLegal(action), action.getName());
		}
		assertTrue(isLegal(PlayerAction.MOVE));
	}

	@Test
	void illegallySubstitutedPlayerMayOnlyMove() {
		game.getFieldModel().addCardEffect(player(ACTOR), CardEffect.ILLEGALLY_SUBSTITUTED);

		for (PlayerAction action : Arrays.asList(PlayerAction.BLOCK, PlayerAction.BLITZ_MOVE, PlayerAction.FOUL_MOVE,
			PlayerAction.PASS_MOVE, PlayerAction.HAND_OVER_MOVE)) {
			assertFalse(isLegal(action), action.getName());
		}
		assertTrue(isLegal(PlayerAction.MOVE));
	}

	@Test
	void actionsLimitedToOncePerTurnAreNotRepeated() {
		game.getTurnData().setBlitzUsed(true);
		game.getTurnData().setFoulUsed(true);
		game.getTurnData().setPassUsed(true);
		game.getTurnData().setHandOverUsed(true);

		for (PlayerAction action : Arrays.asList(PlayerAction.BLITZ_MOVE, PlayerAction.FOUL_MOVE, PlayerAction.PASS_MOVE,
			PlayerAction.HAND_OVER_MOVE)) {
			assertFalse(isLegal(action), action.getName());
		}
		assertTrue(isLegal(PlayerAction.BLOCK));
	}

	@Test
	void turnModeLimitsTheActions() {
		for (TurnMode turnMode : Arrays.asList(TurnMode.KICKOFF_RETURN, TurnMode.PASS_BLOCK, TurnMode.DUMP_OFF_PASS_BLOCK)) {
			game.setTurnMode(turnMode);
			assertLegalActions(EnumSet.of(PlayerAction.MOVE));
		}

		give(ACTOR, "Bombardier");
		game.setTurnMode(TurnMode.BLITZ);
		for (PlayerAction action : Arrays.asList(PlayerAction.BLOCK, PlayerAction.FOUL_MOVE, PlayerAction.THROW_BOMB)) {
			assertFalse(isLegal(action), action.getName());
		}
		assertTrue(isLegal(PlayerAction.BLITZ_MOVE));
	}
}
