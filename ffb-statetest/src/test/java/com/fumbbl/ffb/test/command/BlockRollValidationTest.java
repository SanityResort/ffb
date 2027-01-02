package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.ReRollSource;
import com.fumbbl.ffb.ReRollSources;
import com.fumbbl.ffb.ReRolledActions;
import com.fumbbl.ffb.dialog.DialogBlockRollPropertiesParameter;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.net.commands.ClientCommandUseBrawler;
import com.fumbbl.ffb.net.commands.ClientCommandUseConsummateReRollForBlock;
import com.fumbbl.ffb.net.commands.ClientCommandUseHatred;
import com.fumbbl.ffb.net.commands.ClientCommandUseMultiBlockDiceReRoll;
import com.fumbbl.ffb.net.commands.ClientCommandUseProReRollForBlock;
import com.fumbbl.ffb.net.commands.ClientCommandUseReRoll;
import com.fumbbl.ffb.net.commands.ClientCommandUseSingleBlockDieReRoll;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.util.bb2025.BlockDiceSelectionService;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.TestRolls;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockRollValidationTest extends BlockCommandTestBase {

	private static final int STRONGER = 4;
	private static final int WEAKER = 2;

	// selection of the block result

	@Test
	void onlyTheChoosingCoachSelectsOneOfTheRolledDice() throws Exception {
		setUp(STRONGER, skills());
		block("pushback", "skull");

		defenderIsIgnored(Commands.blockChoice(1));
		attackerIsIgnored(Commands.blockChoice(-1));
		attackerIsIgnored(Commands.blockChoice(2));

		attacker(Commands.blockChoice(0));
		assertStep(StepId.PUSHBACK);
	}

	@Test
	void opponentSelectsTheResultOfTheWeakerPlayer() throws Exception {
		setUp(WEAKER, skills());
		block("pushback", "skull");

		attackerIsIgnored(Commands.blockChoice(0));
		defenderIsIgnored(Commands.blockChoice(2));

		defender(Commands.blockChoice(0));
		assertStep(StepId.PUSHBACK);
	}

	@Test
	void weakerAttackerDecidesAboutTheReRollButNotAboutTheResult() throws Exception {
		setUp(WEAKER, skills("Pro"));
		block("pushback", "skull");

		attackerIsIgnored(Commands.blockChoice(0));
		defenderIsIgnored(Commands.blockChoice(0));
		defenderIsIgnored(reRoll(null));

		attacker(reRoll(null));
		attackerIsIgnored(Commands.blockChoice(0));
		attackerIsIgnored(new ClientCommandUseProReRollForBlock(0));
		defenderIsIgnored(reRoll(null));

		defender(Commands.blockChoice(0));
		assertStep(StepId.PUSHBACK);
	}

	// re-rolls

	@Test
	void opponentCanNotReRollTheBlockDice() throws Exception {
		setUp(STRONGER, skills("Pro", "Brawler", "Savage Blow", "Lord of Chaos", "Halfling Luck"));
		game.getTurnDataHome().setReRolls(1);
		block("bothdown", "skull");

		for (NetCommand command : Arrays.asList(reRoll(ReRollSources.TEAM_RE_ROLL), reRoll(null),
			new ClientCommandUseProReRollForBlock(0), new ClientCommandUseBrawler(null),
			new ClientCommandUseConsummateReRollForBlock(0), new ClientCommandUseMultiBlockDiceReRoll(new int[]{0}),
			new ClientCommandUseSingleBlockDieReRoll(0, ReRollSources.LORD_OF_CHAOS))) {
			defenderIsIgnored(command);
		}
	}

	@Test
	void reRolledDiceHaveToBePartOfTheRoll() throws Exception {
		setUp(STRONGER, skills("Pro", "Savage Blow", "Lord of Chaos", "Halfling Luck"));
		block("bothdown", "skull");

		for (int die : new int[]{-1, 2}) {
			attackerIsIgnored(new ClientCommandUseProReRollForBlock(die));
			attackerIsIgnored(new ClientCommandUseConsummateReRollForBlock(die));
			attackerIsIgnored(new ClientCommandUseSingleBlockDieReRoll(die, ReRollSources.LORD_OF_CHAOS));
			attackerIsIgnored(new ClientCommandUseMultiBlockDiceReRoll(new int[]{0, die}));
		}
		attackerIsIgnored(new ClientCommandUseMultiBlockDiceReRoll(new int[0]));
		attackerIsIgnored(new ClientCommandUseMultiBlockDiceReRoll(new int[]{1, 1}));
	}

	@Test
	void sourcesForASingleDieNeedADie() throws Exception {
		setUp(STRONGER, skills("Pro", "Lord of Chaos"));
		game.getTurnDataHome().setReRolls(1);
		block("bothdown", "skull");

		attackerIsIgnored(reRoll(ReRollSources.PRO));
		attackerIsIgnored(reRoll(ReRollSources.LORD_OF_CHAOS));
		attackerIsIgnored(new ClientCommandUseSingleBlockDieReRoll(0, ReRollSources.TEAM_RE_ROLL));
		attackerIsIgnored(new ClientCommandUseSingleBlockDieReRoll(0, ReRollSources.WOODLAND_FURY));
		attackerIsIgnored(new ClientCommandUseSingleBlockDieReRoll(0, null));
	}

	@Test
	void sourcesTheAttackerDoesNotHaveAreIgnored() throws Exception {
		setUp(STRONGER, skills());
		block("bothdown", "skull");

		for (NetCommand command : Arrays.asList(reRoll(ReRollSources.TEAM_RE_ROLL),
			new ClientCommandUseProReRollForBlock(0), new ClientCommandUseBrawler(null), new ClientCommandUseHatred(null),
			new ClientCommandUseConsummateReRollForBlock(0), new ClientCommandUseMultiBlockDiceReRoll(new int[]{0}))) {
			attackerIsIgnored(command);
		}
	}

	@Test
	void everySourceReRollsTheSelectedDice() throws Exception {
		assertReRolled(new ClientCommandUseProReRollForBlock(1), new int[]{2, 5}, 5, 6);
		assertReRolled(new ClientCommandUseConsummateReRollForBlock(0), new int[]{5, 1}, 5);
		assertReRolled(new ClientCommandUseSingleBlockDieReRoll(1, ReRollSources.LORD_OF_CHAOS), new int[]{2, 5}, 5);
		assertReRolled(new ClientCommandUseMultiBlockDiceReRoll(new int[]{0, 1}), new int[]{5, 5}, 5);
		assertReRolled(new ClientCommandUseBrawler(null), new int[]{5, 1}, 5);
		assertReRolled(reRoll(ReRollSources.TEAM_RE_ROLL), new int[]{5, 5}, 5);
	}

	private void assertReRolled(NetCommand command, int[] expectedRoll, int reRolledDie, int... proRoll) throws Exception {
		setUp(STRONGER, skills("Pro", "Brawler", "Savage Blow", "Lord of Chaos", "Halfling Luck"));
		game.getTurnDataHome().setReRolls(1);
		block("bothdown", "skull");
		TestRolls.on(state).general(proRoll);
		TestRolls.on(state).general(reRolledDie, reRolledDie);

		attacker(command);

		DialogBlockRollPropertiesParameter dialog = (DialogBlockRollPropertiesParameter) game.getDialogParameter();
		assertEquals(Arrays.toString(expectedRoll), Arrays.toString(dialog.getBlockRoll()), command.getId().getName());
		assertFalse(dialog.hasActualReRoll());
	}

	@Test
	void blockDiceCanBeReRolledOnlyOnce() throws Exception {
		setUp(STRONGER, skills("Pro", "Brawler"));
		game.getTurnDataHome().setReRolls(2);
		block("bothdown", "skull");
		TestRolls.on(state).block("bothdown", "skull");
		attacker(reRoll(ReRollSources.TEAM_RE_ROLL));
		assertEquals(1, game.getTurnDataHome().getReRolls());

		attackerIsIgnored(reRoll(null));
		attackerIsIgnored(reRoll(ReRollSources.TEAM_RE_ROLL));
		attackerIsIgnored(new ClientCommandUseProReRollForBlock(0));
		attackerIsIgnored(new ClientCommandUseBrawler(null));

		attacker(Commands.blockChoice(0));
		assertEquals(1, game.getTurnDataHome().getReRolls());
	}

	@Test
	void sourcesForASingleBlockDieAreFoundByTheirSkillProperty() throws Exception {
		setUp(STRONGER, skills());
		BlockDiceSelectionService service = new BlockDiceSelectionService();

		for (ReRollSource source : Arrays.asList(ReRollSources.LORD_OF_CHAOS, ReRollSources.UNSTOPPABLE_MOMENTUM,
			ReRollSources.WOODLAND_FURY, ReRollSources.WORKING_IN_TANDEM)) {
			assertTrue(service.isSingleBlockDieSource(game, source), source.getName(game));
		}
		for (ReRollSource source : Arrays.asList(ReRollSources.TEAM_RE_ROLL, ReRollSources.PRO, ReRollSources.BRAWLER,
			ReRollSources.SAVAGE_BLOW, ReRollSources.HALFLING_LUCK)) {
			assertFalse(service.isSingleBlockDieSource(game, source), source.getName(game));
		}
		assertFalse(service.isSingleBlockDieSource(game, null));
	}

	@Test
	void everySkillWithASourceForASingleBlockDieHasTheProperty() throws Exception {
		setUp(STRONGER, skills());

		for (Skill skill : game.getRules().getSkillFactory().getSkills()) {
			assertEquals(skill.getRerollSource(ReRolledActions.SINGLE_BLOCK_DIE) != null,
				skill.hasSkillProperty(NamedProperties.canRerollSingleBlockDie), skill.getName());
		}
	}

	private ClientCommandUseReRoll reRoll(ReRollSource source) {
		return new ClientCommandUseReRoll(ReRolledActions.BLOCK, source);
	}
}
