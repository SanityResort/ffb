package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.TestServer;

import org.junit.jupiter.api.BeforeEach;

/**
 * Two players per team on the pitch and one in the reserves, the home team is active.
 */
abstract class SetupServiceTestBase {

	protected GameState state;
	protected Game game;

	@BeforeEach
	void setUpGame() throws Exception {
		PlayerState reserve = new PlayerState(PlayerState.RESERVE);
		state = new GameStateBuilder(new TestServer().getGameState())
			.withTeam(true, team -> team
				.player("home1", player -> player.at(5, 5).stats(6, 3, 3, 4, 8))
				.player("home2", player -> player.at(6, 6).stats(6, 3, 3, 4, 8))
				.player("homeReserve", player -> player.at(-1, 0).stats(6, 3, 3, 4, 8).state(reserve)))
			.withTeam(false, team -> team
				.player("away1", player -> player.at(20, 5).stats(6, 3, 3, 4, 8))
				.player("away2", player -> player.at(19, 6).stats(6, 3, 3, 4, 8).skill("No Ball"))
				.player("awayReserve", player -> player.at(30, 0).stats(6, 3, 3, 4, 8).state(reserve)))
			.build();
		game = state.getGame();
		game.setHomePlaying(true);
		game.setTurnMode(TurnMode.SETUP);
	}

	protected Player<?> player(String id) {
		return game.getPlayerById(id);
	}

	protected FieldCoordinate square(String id) {
		return game.getFieldModel().getPlayerCoordinate(player(id));
	}

	protected PlayerState playerState(String id) {
		return game.getFieldModel().getPlayerState(player(id));
	}
}
