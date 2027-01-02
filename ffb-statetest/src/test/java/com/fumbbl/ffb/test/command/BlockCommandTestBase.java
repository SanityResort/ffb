package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.dialog.DialogSkillUseParameter;
import com.fumbbl.ffb.factory.SkillFactory;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.net.commands.ClientCommandUseSkill;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.StepEngine;
import com.fumbbl.ffb.test.TestRolls;
import com.fumbbl.ffb.test.TestServer;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Plays blocks with a session per coach, so the sender of each command matters.
 */
abstract class BlockCommandTestBase extends CommandTestBase {

	protected static final String ATTACKER = "home1";
	protected static final String DEFENDER = "away1";
	protected static final String OTHER_DEFENDER = "away2";

	protected static final FieldCoordinate ATTACKER_SQUARE = new FieldCoordinate(7, 7);
	protected static final FieldCoordinate DEFENDER_SQUARE = new FieldCoordinate(8, 7);
	protected static final FieldCoordinate OTHER_DEFENDER_SQUARE = new FieldCoordinate(9, 9);

	protected String rule = "BB2025";

	protected void setUp(int attackerStrength, String[] attackerSkills, String... defenderSkills) throws Exception {
		TestServer testServer = new TestServer();
		state = new GameStateBuilder(testServer.getGameState())
			.withRule(rule).withWeather(Weather.NICE).withBallAt(20, 1)
			.withTeam(true, team -> team
				.player(ATTACKER, player -> {
					player.at(7, 7).stats(6, attackerStrength, 3, 5, 9);
					Arrays.stream(attackerSkills).forEach(player::skill);
				}))
			.withTeam(false, team -> team
				.player(DEFENDER, player -> {
					player.at(8, 7).stats(6, 3, 3, 5, 9);
					Arrays.stream(defenderSkills).forEach(player::skill);
				})
				.player(OTHER_DEFENDER, player -> player.at(9, 9).stats(6, 3, 3, 5, 9)))
			.build();
		game = state.getGame();
		game.setHomePlaying(true);
		game.getTurnDataHome().setReRolls(0);
		registerCoaches(testServer);
		StepEngine.start(state);
	}

	protected static String[] skills(String... names) {
		return names;
	}

	protected void block(String... rolls) {
		attacker(Commands.selectPlayer(ATTACKER, PlayerAction.BLOCK));
		TestRolls.on(state).block(rolls);
		attacker(Commands.block(ATTACKER, DEFENDER));
	}

	protected void attacker(NetCommand command) {
		state.handleCommand(new ReceivedCommand(command, homeCoach));
	}

	protected void defender(NetCommand command) {
		state.handleCommand(new ReceivedCommand(command, awayCoach));
	}

	protected void attackerIsIgnored(NetCommand command) {
		assertIgnored(command, homeCoach);
	}

	protected void defenderIsIgnored(NetCommand command) {
		assertIgnored(command, awayCoach);
	}

	protected void assertAsked(String playerId, String skillName) {
		DialogSkillUseParameter dialog = (DialogSkillUseParameter) game.getDialogParameter();
		assertNotNull(dialog);
		assertEquals(playerId, dialog.getPlayerId());
		assertEquals(skillName, dialog.getSkill().getName());
	}

	protected ClientCommandUseSkill useSkill(String name, boolean use, String playerId) {
		Skill skill = game.<SkillFactory>getFactory(FactoryType.Factory.SKILL).forName(name);
		assertNotNull(skill, name);
		return new ClientCommandUseSkill(skill, use, playerId, null, false);
	}
}
