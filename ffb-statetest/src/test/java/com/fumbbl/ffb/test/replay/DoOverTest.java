package com.fumbbl.ffb.test.replay;

import com.eclipsesource.json.JsonArray;
import com.eclipsesource.json.JsonObject;
import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.CommonProperty;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.GameStatus;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerType;
import com.fumbbl.ffb.dialog.DialogStartGameParameter;
import com.fumbbl.ffb.factory.SkillFactory;
import com.fumbbl.ffb.json.IJsonOption;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Roster;
import com.fumbbl.ffb.model.RosterPosition;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.net.ServerStatus;
import com.fumbbl.ffb.net.commands.ClientCommandDoOver;
import com.fumbbl.ffb.net.commands.ServerCommandDoOver;
import com.fumbbl.ffb.replay.DoOverPositionService;
import com.fumbbl.ffb.report.ReportList;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameCache;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.ReplayCache;
import com.fumbbl.ffb.server.ReplayState;
import com.fumbbl.ffb.server.ServerSketchManager;
import com.fumbbl.ffb.server.db.DbQueryFactory;
import com.fumbbl.ffb.server.db.query.DbUserSettingsQuery;
import com.fumbbl.ffb.server.net.ReplaySessionManager;
import com.fumbbl.ffb.server.net.ServerCommunication;
import com.fumbbl.ffb.server.net.SessionManager;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.util.DoOverGameFactory;
import com.fumbbl.ffb.server.util.DoOverService;
import com.fumbbl.ffb.server.util.UtilServerGame;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.StepEngine;
import com.fumbbl.ffb.test.TestServer;
import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Turns the command log of a game into a new game and continues it.
 */
class DoOverTest {

	private static final String REPLAY = "replay";
	private static final long REPLAYED_ID = 7;
	private static final long CREATED_ID = 99;
	private static final FieldCoordinate START = new FieldCoordinate(7, 7);

	private final Session home = mock(Session.class);
	private final Session away = mock(Session.class);
	private final Session spectator = mock(Session.class);

	private FantasyFootballServer server;
	private GameCache gameCache;
	private ServerCommunication communication;
	private GameState replayedGame;
	private int position;

	@BeforeEach
	void setUp() throws Exception {
		server = spy(new TestServer().getServer());
		gameCache = mock(GameCache.class);
		server.setGameCache(gameCache);
		when(gameCache.createGameState(any())).thenAnswer(invocation -> {
			GameState created = new GameState(server);
			created.getGame().setId(CREATED_ID);
			return created;
		});
		DbQueryFactory queryFactory = mock(DbQueryFactory.class);
		DbUserSettingsQuery settingsQuery = mock(DbUserSettingsQuery.class);
		when(settingsQuery.getSettingNames()).thenReturn(new CommonProperty[0]);
		when(settingsQuery.getSettingValues()).thenReturn(new String[0]);
		when(queryFactory.getStatement(any())).thenReturn(settingsQuery);
		doReturn(queryFactory).when(server).getDbQueryFactory();
		doReturn(new ReplaySessionManager()).when(server).getReplaySessionManager();
		doReturn(new ServerSketchManager()).when(server).getSketchManager();
		ReplayCache replayCache = new ReplayCache(server);
		doReturn(replayCache).when(server).getReplayCache();

		replayedGame = playGame("BB2025");
		position = new DoOverPositionService()
			.findPosition(Arrays.asList(replayedGame.getGameLog().getServerCommands()), Integer.MAX_VALUE);

		communication = mock(ServerCommunication.class);
		server.setCommunication(communication);
	}

	/**
	 * Logs the commands the server would send: start of the turn, activation of home1, move of home1
	 */
	private GameState playGame(String rule) {
		GameState state = new GameState(server);
		state.getGame().setDialogParameter(new DialogStartGameParameter());
		state.getGame().setId(REPLAYED_ID);
		new GameStateBuilder(state).withRule(rule)
			.withTeam(true, team -> team
				.player("home1", player -> player.at(7, 7).position("lineman").stats(6, 3, 3, 5, 8).skill("Block"))
				.player("home2", player -> player.at(3, 3).position("lineman").stats(6, 3, 3, 5, 8)))
			.withTeam(false, team -> team
				.player("away1", player -> player.at(20, 7).position("lineman").stats(6, 3, 3, 5, 8)))
			.build();
		Game game = state.getGame();
		game.getTeamHome().updateRoster(roster(game), false, game.getRules());
		game.getTeamAway().updateRoster(roster(game), false, game.getRules());
		game.getTeamHome().setCoach("originalHome");
		game.getTeamAway().setCoach("originalAway");
		game.setHomePlaying(true);
		game.getTurnDataHome().setTurnNr(3);
		game.getTurnDataHome().setReRolls(2);
		game.setDialogParameter(null);
		sync(state);

		StepEngine.start(state);
		StepEngine.respond(state, Commands.selectPlayer("home1", PlayerAction.MOVE));
		assertEquals("home1", game.getActingPlayer().getPlayerId());
		sync(state);

		game.getFieldModel().setPlayerCoordinate(game.getPlayerById("home1"), new FieldCoordinate(8, 7));
		game.getTurnDataHome().setReRolls(1);
		sync(state);
		return state;
	}

	private Roster roster(Game game) {
		RosterPosition lineman = new RosterPosition("lineman");
		lineman.setName("Lineman");
		lineman.setType(PlayerType.REGULAR);
		Roster source = new Roster();
		source.setId("roster");
		source.setName("Roster");
		JsonObject json = source.toJsonValue();
		JsonArray positions = new JsonArray();
		positions.add(lineman.toJsonValue());
		json.set(IJsonOption.POSITION_ARRAY.getKey(), positions);
		return new Roster().initFrom(game.getRules(), json);
	}

	private void sync(GameState state) {
		UtilServerGame.syncGameModel(state, new ReportList(), null, null);
	}

	@Test
	void createdGameHasTheStateBeforeTheActivation() {
		GameState created = new DoOverGameFactory(server).create(replayedGame, position, "homeCoach", "awayCoach");

		Game game = created.getGame();
		assertEquals(CREATED_ID, created.getId());
		assertEquals(GameStatus.ACTIVE, created.getStatus());
		assertTrue(created.isDoOver());
		assertTrue(game.isTesting());
		assertNotNull(game.getStarted());
		assertNull(game.getFinished());
		assertEquals("homeCoach", game.getTeamHome().getCoach());
		assertEquals("awayCoach", game.getTeamAway().getCoach());
		assertNull(game.getActingPlayer().getPlayerId());
		assertEquals(START, game.getFieldModel().getPlayerCoordinate(game.getPlayerById("home1")));
		assertEquals(3, game.getTurnDataHome().getTurnNr());
		assertEquals(2, game.getTurnDataHome().getReRolls());
		SkillFactory skillFactory = game.getFactory(FactoryType.Factory.SKILL);
		assertTrue(Arrays.asList(game.getPlayerById("home1").getSkills()).contains(skillFactory.forName("Block")));
		assertEquals(position, created.getGameLog().getServerCommands().length);
	}

	@Test
	void createdGameCanBeContinuedWithAnotherPlayer() {
		GameState created = new DoOverGameFactory(server).create(replayedGame, position, "homeCoach", "awayCoach");

		assertEquals(StepId.INIT_SELECTING, StepEngine.start(created).getId());
		StepEngine.respond(created, Commands.selectPlayer("home2", PlayerAction.MOVE));

		assertEquals("home2", created.getGame().getActingPlayer().getPlayerId());
		assertEquals(PlayerAction.MOVE, created.getGame().getActingPlayer().getPlayerAction());
	}

	@Test
	void createdGameCanBeRestoredFromTheDatabase() {
		GameState created = new DoOverGameFactory(server).create(replayedGame, position, "homeCoach", "awayCoach");

		GameState restored = new GameState(server);
		restored.initFrom(restored.getGame().getRules(), created.toJsonValue());

		assertTrue(restored.isDoOver());
		assertTrue(restored.getGame().isTesting());
		assertEquals(START,
			restored.getGame().getFieldModel().getPlayerCoordinate(restored.getGame().getPlayerById("home1")));
	}

	@Test
	void positionsDuringAnActivationAreRejected() {
		DoOverGameFactory factory = new DoOverGameFactory(server);

		assertThrows(RuntimeException.class, () -> factory.create(replayedGame, position + 1, "homeCoach", "awayCoach"));
		verify(gameCache, never()).createGameState(any());
	}

	@Test
	void otherRulesAreRejected() {
		GameState oldRules = playGame("BB2020");

		assertThrows(RuntimeException.class,
			() -> new DoOverGameFactory(server).create(oldRules, position, "homeCoach", "awayCoach"));
		verify(gameCache, never()).createGameState(any());
	}

	@Test
	void conversionMovesAllSessionsFromTheReplayToTheGame() {
		joinReplay();
		ClientCommandDoOver request = new ClientCommandDoOver(position, "homeCoach", "awayCoach");
		DoOverService service = new DoOverService(server);
		assertTrue(service.isValid(request, spectator));

		service.convert(request, spectator, replayedGame);

		ReplaySessionManager replaySessions = server.getReplaySessionManager();
		SessionManager sessions = server.getSessionManager();
		for (Session session : Arrays.asList(home, away, spectator)) {
			assertFalse(replaySessions.has(session));
			assertEquals(CREATED_ID, sessions.getGameIdForSession(session));
		}
		assertNull(server.getReplayCache().replayState(REPLAY));
		assertEquals(home, sessions.getSessionOfHomeCoach(CREATED_ID));
		assertEquals(away, sessions.getSessionOfAwayCoach(CREATED_ID));
		assertEquals(ClientMode.SPECTATOR, sessions.getModeForSession(spectator));
		assertEquals(ClientMode.DO_OVER, announcedMode(home));
		assertEquals(ClientMode.DO_OVER, announcedMode(away));
		assertEquals(ClientMode.SPECTATOR, announcedMode(spectator));
		verify(communication, atLeastOnce()).sendGameState(any(GameState.class));
	}

	@Test
	void failedConversionKeepsTheReplay() {
		joinReplay();

		new DoOverService(server).convert(new ClientCommandDoOver(position + 1, "homeCoach", "awayCoach"), spectator, replayedGame);

		verify(communication).sendStatus(spectator, ServerStatus.DO_OVER_UNAVAILABLE, null);
		for (Session session : Arrays.asList(home, away, spectator)) {
			assertTrue(server.getReplaySessionManager().has(session));
			assertEquals(0, server.getSessionManager().getGameIdForSession(session));
		}
		assertNotNull(server.getReplayCache().replayState(REPLAY));
	}

	@Test
	void requestsAreOnlyValidFromTheControllingCoachForTwoJoinedCoaches() {
		joinReplay();
		DoOverService service = new DoOverService(server);

		assertFalse(service.isValid(new ClientCommandDoOver(position, "homeCoach", "awayCoach"), home));
		assertFalse(service.isValid(new ClientCommandDoOver(position, "homeCoach", "homeCoach"), spectator));
		assertFalse(service.isValid(new ClientCommandDoOver(position, "homeCoach", "missing"), spectator));
		assertFalse(service.isValid(new ClientCommandDoOver(position, null, "awayCoach"), spectator));
		assertTrue(service.isValid(new ClientCommandDoOver(position, "controlling", "awayCoach"), spectator));
	}

	@Test
	void coachNamesThatWereNotVerifiedAreMarkedAsSuch() {
		joinReplay();
		server.getReplaySessionManager().setAuthenticatedCoach(home, "homeCoach");

		new DoOverService(server).convert(new ClientCommandDoOver(position, "homeCoach", "awayCoach"), spectator, replayedGame);

		assertTrue(server.getSessionManager().isSessionVerified(home));
		assertFalse(server.getSessionManager().isSessionVerified(away));
	}

	private void joinReplay() {
		// first session gets the control
		server.getReplaySessionManager().addSession(spectator, REPLAY, "controlling");
		server.getReplaySessionManager().addSession(home, REPLAY, "homeCoach");
		server.getReplaySessionManager().addSession(away, REPLAY, "awayCoach");
		server.getReplayCache().add(new ReplayState(REPLAY, REPLAYED_ID));
	}

	private ClientMode announcedMode(Session session) {
		ArgumentCaptor<NetCommand> captor = ArgumentCaptor.forClass(NetCommand.class);
		verify(communication, atLeastOnce()).send(eq(session), captor.capture(), anyBoolean());
		return captor.getAllValues().stream().filter(command -> command instanceof ServerCommandDoOver)
			.map(command -> ((ServerCommandDoOver) command).getClientMode()).findFirst().orElse(null);
	}
}
