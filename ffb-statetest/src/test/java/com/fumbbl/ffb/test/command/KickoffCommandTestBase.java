package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.model.Keyword;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.change.ModelChange;
import com.fumbbl.ffb.model.change.ModelChangeId;
import com.fumbbl.ffb.net.commands.ClientCommandEndTurn;
import com.fumbbl.ffb.net.commands.ClientCommandSetupPlayer;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepFactory;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterSet;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.StepEngine;
import com.fumbbl.ffb.test.TestServer;

import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.BeforeEach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Two complete teams after setup with the home team kicking. The away team uses the mirrored setup, so a client of
 * either team sees its own players on the same squares.
 */
abstract class KickoffCommandTestBase extends CommandTestBase {

	protected static final int[][] SETUP = {
		{12, 6}, {12, 7}, {12, 8}, {3, 1}, {3, 3}, {3, 5}, {3, 7}, {3, 9}, {3, 11}, {3, 13}, {0, 7}
	};
	protected static final String LINE_PLAYER = "0";
	protected static final String PLAYER = "3";
	protected static final String OTHER_PLAYER = "4";
	protected static final String LAST_PLAYER = "10";
	protected static final String RESERVE_LINEMAN = "Lineman";
	protected static final String RESERVE_BLITZER = "Blitzer";
	protected static final String KNOCKED_OUT = "KnockedOut";

	protected TestServer testServer;
	protected final List<ModelChange> modelChanges = new ArrayList<>();

	@BeforeEach
	void setUpTeams() throws Exception {
		setUpTeams("BB2025");
	}

	protected void setUpTeams(String rule) throws Exception {
		testServer = new TestServer();
		state = new GameStateBuilder(testServer.getGameState())
			.withRule(rule).withWeather(Weather.NICE)
			.withTeam(true, team -> addPlayers(team, true))
			.withTeam(false, team -> addPlayers(team, false))
			.build();
		game = state.getGame();
		game.setHomePlaying(true);
		game.setTurnMode(TurnMode.KICKOFF);
		registerCoaches(testServer);
		game.addObserver(modelChanges::add);
	}

	private void addPlayers(GameStateBuilder.TeamDef team, boolean home) {
		for (int index = 0; index < SETUP.length; index++) {
			FieldCoordinate square = new FieldCoordinate(SETUP[index][0], SETUP[index][1]);
			team.player(prefix(home) + index, at(server(square, home), player -> player.position("blitzer", Keyword.BLITZER)));
		}
		PlayerState reserve = new PlayerState(PlayerState.RESERVE);
		team.player(prefix(home) + RESERVE_LINEMAN, at(server(reserveSquare(0), home),
			player -> player.position("lineman", Keyword.LINEMAN).state(reserve)));
		team.player(prefix(home) + RESERVE_BLITZER, at(server(reserveSquare(1), home),
			player -> player.position("blitzer", Keyword.BLITZER).state(reserve)));
		team.player(prefix(home) + KNOCKED_OUT, at(server(new FieldCoordinate(FieldCoordinate.KO_HOME_X, 0), home),
			player -> player.position("lineman", Keyword.LINEMAN).state(new PlayerState(PlayerState.KNOCKED_OUT))));
	}

	private Consumer<GameStateBuilder.PlayerDef> at(FieldCoordinate square,
		Consumer<GameStateBuilder.PlayerDef> config) {
		return player -> config.accept(player.at(square.getX(), square.getY()).stats(6, 3, 3, 4, 8));
	}

	private FieldCoordinate server(FieldCoordinate clientSquare, boolean home) {
		return home ? clientSquare : clientSquare.transform();
	}

	private String prefix(boolean home) {
		return home ? "home" : "away";
	}

	protected static FieldCoordinate reserveSquare(int index) {
		return new FieldCoordinate(FieldCoordinate.RSV_HOME_X, index);
	}

	protected IStep start(StepId stepId, StepParameter... parameters) {
		StepParameterSet parameterSet = new StepParameterSet();
		for (StepParameter parameter : parameters) {
			parameterSet.add(parameter);
		}
		IStep step = new StepFactory(state).create(stepId, null, parameterSet);
		for (StepParameter parameter : parameters) {
			step.setParameter(parameter);
		}
		state.getStepStack().push(step);
		return StepEngine.start(state);
	}

	protected Session coach(String teamPrefix) {
		return "home".equals(teamPrefix) ? homeCoach : awayCoach;
	}

	protected Player<?> player(String playerId) {
		return game.getPlayerById(playerId);
	}

	protected ClientCommandSetupPlayer place(String playerId, int x, int y) {
		return new ClientCommandSetupPlayer(playerId, new FieldCoordinate(x, y));
	}

	protected ClientCommandEndTurn endTurn(String playerId, int x, int y) {
		return endTurn(Collections.singletonMap(playerId, new FieldCoordinate(x, y)));
	}

	protected ClientCommandEndTurn endTurn(Map<String, FieldCoordinate> coordinates) {
		return new ClientCommandEndTurn(game.getTurnMode(), coordinates);
	}

	/**
	 * The coordinates of all players the official client adds to the end turn command.
	 */
	protected Map<String, FieldCoordinate> clientCoordinates(boolean home) {
		Map<String, FieldCoordinate> coordinates = new HashMap<>();
		for (Player<?> player : (home ? game.getTeamHome() : game.getTeamAway()).getPlayers()) {
			if (game.getFieldModel().getPlayerState(player).canBeMovedDuringSetup()) {
				FieldCoordinate coordinate = game.getFieldModel().getPlayerCoordinate(player);
				coordinates.put(player.getId(), home ? coordinate : coordinate.transform());
			}
		}
		return coordinates;
	}

	protected boolean wasPositionSent(String playerId) {
		return modelChanges.stream().anyMatch(change ->
			change.getChangeId() == ModelChangeId.FIELD_MODEL_SET_PLAYER_COORDINATE && playerId.equals(change.getKey())
				&& square(playerId).equals(change.getValue()));
	}
}
