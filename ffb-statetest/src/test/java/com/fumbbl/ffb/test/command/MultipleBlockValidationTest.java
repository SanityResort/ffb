package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.ReRollSource;
import com.fumbbl.ffb.ReRollSources;
import com.fumbbl.ffb.dialog.DialogOpponentBlockSelectionPropertiesParameter;
import com.fumbbl.ffb.dialog.DialogReRollBlockForTargetsPropertiesParameter;
import com.fumbbl.ffb.model.BlockKind;
import com.fumbbl.ffb.model.BlockRollProperties;
import com.fumbbl.ffb.model.BlockTarget;
import com.fumbbl.ffb.net.commands.ClientCommandBlockOrReRollChoiceForTarget;
import com.fumbbl.ffb.net.commands.ClientCommandSynchronousMultiBlock;
import com.fumbbl.ffb.net.commands.ClientCommandUseBrawler;
import com.fumbbl.ffb.net.commands.ClientCommandUseHatred;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.TestRolls;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultipleBlockValidationTest extends BlockCommandTestBase {

	// the strength is reduced by 2 for both blocks and the targets assist each other
	private static final int TWO_DICE = 7;
	private static final int ONE_DIE = 6;
	private static final int OPPONENT_SELECTS = 4;

	@Test
	void attackerSelectsOneOfTheRolledDiceOfEachTarget() throws Exception {
		multipleBlock(TWO_DICE, skills(), "pushback", "skull", "pushback", "skull");

		defenderIsIgnored(select(DEFENDER, 0));
		attackerIsIgnored(select(DEFENDER, 2));
		attackerIsIgnored(select(ATTACKER, 0));
		attackerIsIgnored(select("unknown", 0));

		attacker(select(DEFENDER, 0));
		attackerIsIgnored(select(DEFENDER, 1));
		attacker(select(OTHER_DEFENDER, 0));
		assertNotEquals(StepId.BLOCK_ROLL_MULTIPLE, state.getCurrentStep().getId());
	}

	@Test
	void opponentSelectsAfterTheAttackerDeclinedTheReRolls() throws Exception {
		multipleBlock(OPPONENT_SELECTS, skills("Pro"), "pushback", "skull", "pushback", "skull");
		assertTrue(game.getDialogParameter() instanceof DialogReRollBlockForTargetsPropertiesParameter);

		attackerIsIgnored(select(DEFENDER, 0));
		defenderIsIgnored(select(DEFENDER, 0));
		defenderIsIgnored(select(DEFENDER, -1));

		attacker(select(DEFENDER, -1));
		attackerIsIgnored(select(DEFENDER, -1));
		attacker(select(OTHER_DEFENDER, -1));
		assertTrue(game.getDialogParameter() instanceof DialogOpponentBlockSelectionPropertiesParameter);

		attackerIsIgnored(select(DEFENDER, 0));
		attackerIsIgnored(reRollWithPro(DEFENDER, 0));
		defenderIsIgnored(select(DEFENDER, 2));
		defender(select(DEFENDER, 0));
		defender(select(OTHER_DEFENDER, 0));
		assertNotEquals(StepId.BLOCK_ROLL_MULTIPLE, state.getCurrentStep().getId());
	}

	@Test
	void reRolledDiceHaveToBePartOfTheRoll() throws Exception {
		multipleBlock(TWO_DICE, skills("Pro", "Lord of Chaos", "Savage Blow"), "bothdown", "skull", "pushback", "skull");

		attackerIsIgnored(reRollWithPro(DEFENDER, -1));
		attackerIsIgnored(reRollWithPro(DEFENDER, 2));
		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.LORD_OF_CHAOS));
		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.LORD_OF_CHAOS, 2));
		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.LORD_OF_CHAOS, 0, 1));
		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.SAVAGE_BLOW, 0, 0));
		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.SAVAGE_BLOW, 0, 2));
		defenderIsIgnored(reRoll(DEFENDER, ReRollSources.SAVAGE_BLOW, 0));
		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.TEAM_RE_ROLL));
		attackerIsIgnored(reRoll("unknown", ReRollSources.SAVAGE_BLOW, 0));

		TestRolls.on(state).general(5);
		attacker(reRoll(DEFENDER, ReRollSources.LORD_OF_CHAOS, 1));
		assertArrayEquals(new int[]{2, 5}, blockRoll(DEFENDER));

		TestRolls.on(state).general(5, 6);
		attacker(reRoll(OTHER_DEFENDER, ReRollSources.SAVAGE_BLOW, 0, 1));
		assertArrayEquals(new int[]{5, 6}, blockRoll(OTHER_DEFENDER));
	}

	@Test
	void targetCanBeReRolledOnlyOnce() throws Exception {
		multipleBlock(TWO_DICE, skills("Pro", "Savage Blow"), "bothdown", "skull", "pushback", "skull");
		TestRolls.on(state).general(6, 5);

		attacker(reRollWithPro(DEFENDER, 1));
		assertArrayEquals(new int[]{2, 5}, blockRoll(DEFENDER));

		attackerIsIgnored(reRoll(DEFENDER, ReRollSources.SAVAGE_BLOW, 0));
		attackerIsIgnored(reRollWithPro(OTHER_DEFENDER, 1));
		attacker(select(DEFENDER, 1));
		attacker(select(OTHER_DEFENDER, 0));
		assertNotEquals(StepId.BLOCK_ROLL_MULTIPLE, state.getCurrentStep().getId());
	}

	@Test
	void brawlerAndHatredAreUsedByTheAttackerOnly() throws Exception {
		multipleBlock(TWO_DICE, skills("Brawler"), "bothdown", "skull", "bothdown", "skull");

		defenderIsIgnored(new ClientCommandUseBrawler(DEFENDER));
		attackerIsIgnored(new ClientCommandUseBrawler(null));
		attackerIsIgnored(new ClientCommandUseHatred(DEFENDER));

		TestRolls.on(state).general(5);
		attacker(new ClientCommandUseBrawler(DEFENDER));
		assertArrayEquals(new int[]{5, 1}, blockRoll(DEFENDER));
		attackerIsIgnored(new ClientCommandUseBrawler(DEFENDER));
	}

	@Test
	void onlyDieIsReRolledEvenIfTheClientDoesNotNameIt() throws Exception {
		multipleBlock(ONE_DIE, skills("Woodland Fury"), "skull", "pushback");
		TestRolls.on(state).general(5);

		attacker(reRoll(DEFENDER, ReRollSources.WOODLAND_FURY));

		assertArrayEquals(new int[]{5}, blockRoll(DEFENDER));
	}

	private void multipleBlock(int strength, String[] attackerSkills, String... rolls) throws Exception {
		String[] skills = Arrays.copyOf(attackerSkills, attackerSkills.length + 1);
		skills[attackerSkills.length] = "Multiple Block";
		setUp(strength, skills);
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(OTHER_DEFENDER), new FieldCoordinate(8, 8));
		attacker(Commands.selectPlayer(ATTACKER, PlayerAction.MULTIPLE_BLOCK));
		TestRolls.on(state).block(rolls);
		attacker(new ClientCommandSynchronousMultiBlock(Arrays.asList(
			new BlockTarget(DEFENDER, BlockKind.BLOCK, playerState(DEFENDER)),
			new BlockTarget(OTHER_DEFENDER, BlockKind.BLOCK, playerState(OTHER_DEFENDER)))));
		assertStep(StepId.BLOCK_ROLL_MULTIPLE);
	}

	private int[] blockRoll(String targetId) {
		return ((DialogReRollBlockForTargetsPropertiesParameter) game.getDialogParameter()).getBlockRolls().stream()
			.filter(roll -> roll.getTargetId().equals(targetId)).map(BlockRollProperties::getBlockRoll)
			.findFirst().orElseThrow(AssertionError::new);
	}

	private ClientCommandBlockOrReRollChoiceForTarget select(String targetId, int index) {
		return new ClientCommandBlockOrReRollChoiceForTarget(targetId, index, -1, null);
	}

	private ClientCommandBlockOrReRollChoiceForTarget reRollWithPro(String targetId, int die) {
		return new ClientCommandBlockOrReRollChoiceForTarget(targetId, -1, die, ReRollSources.PRO);
	}

	private ClientCommandBlockOrReRollChoiceForTarget reRoll(String targetId, ReRollSource source, int... dice) {
		return new ClientCommandBlockOrReRollChoiceForTarget(targetId, -1, -1, source, dice);
	}
}
