package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.factory.SkillFactory;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.RosterPlayer;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.TestServer;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Game with an actor of the home team that is surrounded by players in all relevant positions and states. Skills can be
 * added by each test.
 */
abstract class PlayerActionTestBase {

	protected static final String ACTOR = "actor";
	protected static final String TEAM_MATE = "teamMate";
	protected static final String FAR_TEAM_MATE = "farTeamMate";
	protected static final String RESERVE = "reserve";
	protected static final String OPPONENT = "opponent";
	protected static final String OTHER_OPPONENT = "otherOpponent";
	protected static final String FAR_OPPONENT = "farOpponent";
	protected static final String PRONE_OPPONENT = "proneOpponent";
	protected static final String UNKNOWN = "unknown";

	protected GameState gameState;
	protected Game game;

	@BeforeEach
	void createGame() throws Exception {
		gameState = new GameStateBuilder(new TestServer().getGameState())
			.withRule("BB2025").withWeather(Weather.NICE).withBallAt(7, 7)
			.withTeam(true, team -> team
				.player(ACTOR, player -> player.at(7, 7).stats(6, 3, 3, 4, 9))
				.player(TEAM_MATE, player -> player.at(6, 7).stats(6, 3, 3, 4, 9))
				.player(FAR_TEAM_MATE, player -> player.at(2, 2).stats(6, 3, 3, 4, 9))
				.player(RESERVE, player -> player.at(FieldCoordinate.RSV_HOME_X, 1).stats(6, 3, 3, 4, 9)
					.state(new PlayerState(PlayerState.RESERVE).changeActive(true))))
			.withTeam(false, team -> team
				.player(OPPONENT, player -> player.at(8, 7).stats(6, 3, 3, 4, 9))
				.player(OTHER_OPPONENT, player -> player.at(8, 8).stats(6, 3, 3, 4, 9))
				.player(FAR_OPPONENT, player -> player.at(20, 7).stats(6, 3, 3, 4, 9))
				.player(PRONE_OPPONENT, player -> player.at(8, 6).stats(6, 3, 3, 4, 9)
					.state(new PlayerState(PlayerState.PRONE).changeActive(true))))
			.build();
		game = gameState.getGame();
		game.setHomePlaying(true);
	}

	protected RosterPlayer player(String playerId) {
		return (RosterPlayer) game.getPlayerById(playerId);
	}

	protected void act(PlayerAction action) {
		game.getActingPlayer().setPlayerId(ACTOR);
		game.getActingPlayer().setPlayerAction(action);
	}

	protected Skill skill(String name) {
		Skill skill = game.<SkillFactory>getFactory(FactoryType.Factory.SKILL).forName(name);
		assertNotNull(skill, name);
		return skill;
	}

	protected void give(String playerId, String... skillNames) {
		for (String skillName : skillNames) {
			player(playerId).addSkill(skill(skillName));
		}
	}

	protected PlayerState state(String playerId) {
		return game.getFieldModel().getPlayerState(player(playerId));
	}

	protected void setState(String playerId, PlayerState playerState) {
		game.getFieldModel().setPlayerState(player(playerId), playerState);
	}

	protected void setBase(String playerId, int base) {
		setState(playerId, state(playerId).changeBase(base));
	}

	protected void place(String playerId, int x, int y) {
		game.getFieldModel().setPlayerCoordinate(player(playerId), new FieldCoordinate(x, y));
	}

	protected void looseBall(int x, int y) {
		game.getFieldModel().setBallCoordinate(new FieldCoordinate(x, y));
		game.getFieldModel().setBallMoving(true);
	}
}
