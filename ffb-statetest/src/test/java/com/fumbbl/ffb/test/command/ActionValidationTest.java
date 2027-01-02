package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.factory.SkillFactory;
import com.fumbbl.ffb.model.BlockKind;
import com.fumbbl.ffb.model.BlockTarget;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.TargetSelectionState;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.net.NetCommand;
import com.fumbbl.ffb.net.commands.ClientCommandActingPlayer;
import com.fumbbl.ffb.net.commands.ClientCommandBlock;
import com.fumbbl.ffb.net.commands.ClientCommandConfirm;
import com.fumbbl.ffb.net.commands.ClientCommandFieldCoordinate;
import com.fumbbl.ffb.net.commands.ClientCommandFoul;
import com.fumbbl.ffb.net.commands.ClientCommandGaze;
import com.fumbbl.ffb.net.commands.ClientCommandPuntToCrowd;
import com.fumbbl.ffb.net.commands.ClientCommandSetBlockTargetSelection;
import com.fumbbl.ffb.net.commands.ClientCommandSynchronousMultiBlock;
import com.fumbbl.ffb.net.commands.ClientCommandTargetSelected;
import com.fumbbl.ffb.net.commands.ClientCommandThrowKeg;
import com.fumbbl.ffb.net.commands.ClientCommandThrowTeamMate;
import com.fumbbl.ffb.net.commands.ClientCommandUseSkill;
import com.fumbbl.ffb.net.commands.ClientCommandUseTeamMatesWisdom;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.net.SessionManager;
import com.fumbbl.ffb.server.step.IStep;
import com.fumbbl.ffb.server.step.StepCommandStatus;
import com.fumbbl.ffb.server.step.StepFactory;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.server.step.StepParameterSet;
import com.fumbbl.ffb.server.util.ServerUtilBlock;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.GameStateBuilder;
import com.fumbbl.ffb.test.StepEngine;
import com.fumbbl.ffb.test.TestServer;
import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Activations, declared actions and their targets are only accepted if the client would offer them. Everything else has
 * to be ignored without changing the game.
 */
class ActionValidationTest {

	private static final String ACTOR = "home1";
	private static final String TEAM_MATE = "home2";
	private static final String FAR_TEAM_MATE = "home3";
	private static final String OPPONENT = "away1";
	private static final String OTHER_OPPONENT = "away2";
	private static final String FAR_OPPONENT = "away3";
	private static final String DOWNED_OPPONENT = "away4";
	private static final String RESERVE = "home4";
	private static final String UNKNOWN = "unknown";

	private final Session homeSession = mock(Session.class);
	private final Session awaySession = mock(Session.class);

	private GameState state;
	private Game game;

	private void setUp(String... skills) throws Exception {
		setUp(builder -> {
		}, skills);
	}

	private void setUp(Consumer<GameStateBuilder> config, String... skills) throws Exception {
		TestServer testServer = new TestServer();
		GameStateBuilder builder = new GameStateBuilder(testServer.getGameState())
			.withRule("BB2025").withWeather(Weather.NICE)
			.withTeam(true, team -> team
				.player(ACTOR, player -> {
					player.at(7, 7).stats(6, 3, 3, 5, 8);
					Arrays.stream(skills).forEach(player::skill);
				})
				.player(TEAM_MATE, player -> player.at(6, 7).stats(6, 2, 3, 5, 8).skill("Right Stuff"))
				.player(FAR_TEAM_MATE, player -> player.at(2, 2).stats(6, 2, 3, 5, 8).skill("Right Stuff"))
				.player(RESERVE, player -> player.at(-1, 2).stats(6, 3, 3, 5, 8)
					.state(new PlayerState(PlayerState.RESERVE).changeActive(true))))
			.withTeam(false, team -> team
				.player(OPPONENT, player -> player.at(8, 7).stats(6, 3, 3, 5, 8))
				.player(OTHER_OPPONENT, player -> player.at(8, 8).stats(6, 3, 3, 5, 8))
				.player(FAR_OPPONENT, player -> player.at(20, 7).stats(6, 3, 3, 5, 8))
				.player(DOWNED_OPPONENT, player -> player.at(8, 6).stats(6, 3, 3, 5, 8)
					.state(new PlayerState(PlayerState.PRONE).changeActive(true))));
		config.accept(builder);
		state = builder.build();
		game = state.getGame();
		game.setHomePlaying(true);
		SessionManager sessionManager = testServer.getServer().getSessionManager();
		sessionManager.addSession(homeSession, state.getId(), "homeCoach", ClientMode.PLAYER, true,
			Collections.emptyList());
		sessionManager.addSession(awaySession, state.getId(), "awayCoach", ClientMode.PLAYER, false,
			Collections.emptyList());
		StepEngine.start(state);
	}

	private void setUpWithBall(String... skills) throws Exception {
		setUp(builder -> builder.withBallAt(7, 7), skills);
	}

	// activation

	@Test
	void actionsWithoutTheRequiredSkillAreIgnored() throws Exception {
		setUp();

		for (PlayerAction action : Arrays.asList(PlayerAction.STAB, PlayerAction.CHAINSAW, PlayerAction.CHOMP,
			PlayerAction.PROJECTILE_VOMIT, PlayerAction.BREATHE_FIRE, PlayerAction.MULTIPLE_BLOCK, PlayerAction.THROW_BOMB,
			PlayerAction.ALL_YOU_CAN_EAT, PlayerAction.THROW_KEG, PlayerAction.KICK_EM_BLOCK, PlayerAction.KICK_EM_BLITZ,
			PlayerAction.THE_FLASHING_BLADE, PlayerAction.VICIOUS_VINES, PlayerAction.FURIOUS_OUTPBURST,
			PlayerAction.THEN_I_STARTED_BLASTIN, PlayerAction.GAZE_MOVE, PlayerAction.THROW_TEAM_MATE_MOVE,
			PlayerAction.KICK_TEAM_MATE_MOVE, PlayerAction.PUNT_MOVE, PlayerAction.STAND_UP, PlayerAction.STAND_UP_BLITZ,
			PlayerAction.REMOVE_CONFUSION, PlayerAction.SQUIG_RAGE)) {
			assertIgnored(Commands.selectPlayer(ACTOR, action));
		}
	}

	@Test
	void actionsThatAreNeverDeclaredFirstAreIgnored() throws Exception {
		setUpWithBall("Hail Mary Pass", "Bombardier", "Throw Team-Mate", "Hypnotic Gaze");

		for (PlayerAction action : Arrays.asList(null, PlayerAction.PASS, PlayerAction.HAIL_MARY_PASS,
			PlayerAction.HAIL_MARY_BOMB, PlayerAction.HAND_OVER, PlayerAction.FOUL, PlayerAction.GAZE, PlayerAction.BLITZ,
			PlayerAction.THROW_TEAM_MATE, PlayerAction.MAXIMUM_CARNAGE, PlayerAction.PUTRID_REGURGITATION_BLITZ)) {
			assertIgnored(Commands.selectPlayer(ACTOR, action));
		}
	}

	@Test
	void actionsOfSkilledPlayersAreAccepted() throws Exception {
		assertDeclarable(PlayerAction.STAB, "Stab");
		assertDeclarable(PlayerAction.CHAINSAW, "Chainsaw");
		assertDeclarable(PlayerAction.MULTIPLE_BLOCK, "Multiple Block");
		assertDeclarable(PlayerAction.THROW_BOMB, "Bombardier");
		assertDeclarable(PlayerAction.THROW_KEG, "Beer Barrel Bash!");
		assertDeclarable(PlayerAction.GAZE_MOVE, "Hypnotic Gaze");
		assertDeclarable(PlayerAction.THROW_TEAM_MATE_MOVE, "Throw Team-Mate");
		assertDeclarable(PlayerAction.PUNT_MOVE, "Punt");
		assertDeclarable(PlayerAction.PASS_MOVE);
		assertDeclarable(PlayerAction.HAND_OVER_MOVE);
		assertDeclarable(PlayerAction.FOUL_MOVE);
		assertDeclarable(PlayerAction.BLOCK);
		assertDeclarable(PlayerAction.MOVE);
	}

	private void assertDeclarable(PlayerAction action, String... skills) throws Exception {
		setUpWithBall(skills);

		respond(Commands.selectPlayer(ACTOR, action));

		assertEquals(ACTOR, game.getActingPlayer().getPlayerId(), action.getName());
		assertEquals(action, game.getActingPlayer().getPlayerAction());
	}

	@Test
	void playersThatCanNotActAreIgnored() throws Exception {
		setUp();

		assertIgnored(Commands.selectPlayer(RESERVE, PlayerAction.MOVE));
		assertIgnored(Commands.selectPlayer(OPPONENT, PlayerAction.MOVE));
		assertIgnored(Commands.selectPlayer(UNKNOWN, PlayerAction.MOVE));
	}

	@Test
	void pronePlayerCanNotBlock() throws Exception {
		setUp();
		game.getFieldModel().setPlayerState(game.getPlayerById(ACTOR),
			new PlayerState(PlayerState.PRONE).changeActive(true));

		assertIgnored(Commands.selectPlayer(ACTOR, PlayerAction.BLOCK));

		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		assertEquals(ACTOR, game.getActingPlayer().getPlayerId());
	}

	@Test
	void anotherPlayerCanNotBeActivatedWhileOneIsActing() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));

		assertIgnored(Commands.selectPlayer(TEAM_MATE, PlayerAction.MOVE));

		respond(new ClientCommandActingPlayer(null, null, false));
		respond(Commands.selectPlayer(TEAM_MATE, PlayerAction.MOVE));
		assertEquals(TEAM_MATE, game.getActingPlayer().getPlayerId());
	}

	@Test
	void declaredActionCanNotBeSwappedForAnUnrelatedOne() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));

		assertIgnored(Commands.selectPlayer(ACTOR, PlayerAction.BLOCK));
		assertIgnored(Commands.selectPlayer(ACTOR, PlayerAction.FOUL_MOVE));
		assertIgnored(Commands.selectPlayer(ACTOR, null));
	}

	@Test
	void waitingStepsOnlyAcceptTheActingPlayerAndRelatedActions() throws Exception {
		for (StepId stepId : Arrays.asList(StepId.INIT_MOVING, StepId.INIT_FOULING, StepId.INIT_BLOCKING,
			StepId.INIT_THROW_TEAM_MATE, StepId.INIT_PUNT, StepId.INIT_PASSING)) {
			setUp();
			act(PlayerAction.PASS);
			IStep step = step(stepId);

			assertIgnored(step, Commands.selectPlayer(TEAM_MATE, PlayerAction.PASS), homeSession);
			assertIgnored(step, Commands.selectPlayer(OPPONENT, PlayerAction.PASS), homeSession);
			assertIgnored(step, Commands.selectPlayer(UNKNOWN, PlayerAction.PASS), homeSession);
			assertIgnored(step, Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE), homeSession);
			assertIgnored(step, Commands.selectPlayer(ACTOR, null), homeSession);
			assertIgnored(step, Commands.selectPlayer(ACTOR, PlayerAction.PASS), awaySession);

			assertNotEquals(StepCommandStatus.UNHANDLED_COMMAND,
				send(step, Commands.selectPlayer(ACTOR, PlayerAction.PASS_MOVE), homeSession), stepId.getName());
			assertEquals(PlayerAction.PASS_MOVE, game.getActingPlayer().getPlayerAction());
		}
	}

	@Test
	void waitingStepsIgnoreAnEndTurnOfAnEarlierPhase() throws Exception {
		for (StepId stepId : Arrays.asList(StepId.INIT_MOVING, StepId.INIT_FOULING, StepId.INIT_BLOCKING,
			StepId.INIT_THROW_TEAM_MATE, StepId.INIT_PUNT, StepId.INIT_PASSING, StepId.SELECT_BLITZ_TARGET)) {
			setUp();
			act(PlayerAction.PASS);
			IStep step = step(stepId);

			assertIgnored(step, Commands.endTurn(TurnMode.KICKOFF_RETURN), homeSession);
			assertIgnored(step, Commands.endTurn(TurnMode.REGULAR), awaySession);
		}
	}

	// block

	@Test
	void moveActionDoesNotAllowABlock() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));

		assertIgnored(Commands.block(ACTOR, OPPONENT));
	}

	@Test
	void blockAgainstIllegalTargetIsIgnored() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLOCK));

		for (String target : Arrays.asList(FAR_OPPONENT, DOWNED_OPPONENT, TEAM_MATE, UNKNOWN, null)) {
			assertIgnored(Commands.block(ACTOR, target));
		}

		respond(Commands.block(ACTOR, OPPONENT));
		assertEquals(StepId.BLOCK_ROLL, state.getCurrentStep().getId());
	}

	@Test
	void specialAttacksRequireTheSkill() throws Exception {
		setUp("Stab");
		act(PlayerAction.BLOCK);
		IStep step = step(StepId.INIT_BLOCKING);

		assertIgnored(step, new ClientCommandBlock(ACTOR, OPPONENT, false, true, false, false, false), homeSession);
		assertIgnored(step, new ClientCommandBlock(ACTOR, OPPONENT, false, false, true, false, false), homeSession);
		assertIgnored(step, new ClientCommandBlock(ACTOR, OPPONENT, false, false, false, true, false), homeSession);
		assertIgnored(step, Commands.chomp(ACTOR, OPPONENT), homeSession);
		act(PlayerAction.FOUL);
		assertIgnored(step(StepId.INIT_FOULING), new ClientCommandFoul(ACTOR, DOWNED_OPPONENT, true), homeSession);

		act(PlayerAction.STAB);
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, new ClientCommandBlock(ACTOR, OPPONENT, true, false, false, false, false), homeSession));
	}

	@Test
	void blitzTargetHasToBeAdjacent() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		respond(new ClientCommandTargetSelected(FAR_OPPONENT));

		assertIgnored(Commands.block(ACTOR, FAR_OPPONENT));
	}

	@Test
	void blockSequenceIgnoresIllegalTargets() throws Exception {
		setUp();
		act(PlayerAction.BLOCK);
		IStep step = step(StepId.INIT_BLOCKING);

		assertIgnored(step, Commands.block(ACTOR, FAR_OPPONENT), homeSession);
		assertIgnored(step, Commands.block(ACTOR, TEAM_MATE), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP, send(step, Commands.block(ACTOR, OPPONENT), homeSession));
	}

	@Test
	void ballAndChainPlayerMayChooseTheKindOfABlockAgainstATeamMate() throws Exception {
		setUp("Ball and Chain");
		act(PlayerAction.MOVE);
		IStep step = step(StepId.INIT_BLOCKING, StepParameter.from(StepParameterKey.BLOCK_DEFENDER_ID, TEAM_MATE),
			StepParameter.from(StepParameterKey.ASK_FOR_BLOCK_KIND, true));
		step.start();
		assertEquals(TurnMode.SELECT_BLOCK_KIND, game.getTurnMode());

		assertIgnored(step, Commands.block(ACTOR, OPPONENT), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP, send(step, Commands.block(ACTOR, TEAM_MATE), homeSession));
	}

	@Test
	void additionalBlockDieRequiresTheSkillAndAnAdjacentTarget() throws Exception {
		setUp();
		act(PlayerAction.BLITZ);
		game.getFieldModel().setTargetSelectionState(new TargetSelectionState(OPPONENT).select());
		assertIgnored(step(StepId.INIT_BLOCKING), useSkill("Gored By The Bull"), homeSession);

		setUp("Gored By The Bull");
		act(PlayerAction.BLITZ);
		assertIgnored(step(StepId.INIT_BLOCKING), useSkill("Gored By The Bull"), homeSession);
		game.getFieldModel().setTargetSelectionState(new TargetSelectionState(FAR_OPPONENT).select());
		assertIgnored(step(StepId.INIT_BLOCKING), useSkill("Gored By The Bull"), homeSession);
		game.getFieldModel().setTargetSelectionState(new TargetSelectionState(OPPONENT).select());
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step(StepId.INIT_BLOCKING), useSkill("Gored By The Bull"), homeSession));
	}

	@Test
	void additionalBlockDieStartsTheBlockOfABlitz() throws Exception {
		setUp("Gored By The Bull");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		respond(new ClientCommandTargetSelected(FAR_OPPONENT));
		assertIgnored(useSkill("Gored By The Bull"));

		setUp("Gored By The Bull");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		respond(new ClientCommandTargetSelected(OPPONENT));
		// the die is not offered if the defender chooses, which is the case due to the assist of the other opponent
		assertIgnored(useSkill("Gored By The Bull"));
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(OTHER_OPPONENT), new FieldCoordinate(20, 9));
		ServerUtilBlock.updateDiceDecorations(state);
		respond(useSkill("Gored By The Bull"));
		assertEquals(StepId.BLOCK_ROLL, state.getCurrentStep().getId());
	}

	// multiple block

	@Test
	void multipleBlockRequiresTwoDifferentAdjacentOpponents() throws Exception {
		setUp("Multiple Block");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MULTIPLE_BLOCK));

		assertIgnored(multiBlock());
		assertIgnored(multiBlock(OPPONENT));
		assertIgnored(multiBlock(OPPONENT, OPPONENT));
		assertIgnored(multiBlock(OPPONENT, FAR_OPPONENT));
		assertIgnored(multiBlock(OPPONENT, TEAM_MATE));
		assertIgnored(multiBlock(OPPONENT, UNKNOWN));
		assertIgnored(new ClientCommandSetBlockTargetSelection(FAR_OPPONENT, BlockKind.BLOCK));
		assertIgnored(new ClientCommandSetBlockTargetSelection(UNKNOWN, BlockKind.BLOCK));

		respond(new ClientCommandSetBlockTargetSelection(OPPONENT, BlockKind.BLOCK));
		respond(new ClientCommandSetBlockTargetSelection(OTHER_OPPONENT, BlockKind.BLOCK));
		respond(multiBlock(OPPONENT, OTHER_OPPONENT));
		assertEquals(StepId.BLOCK_ROLL_MULTIPLE, state.getCurrentStep().getId());
	}

	@Test
	void multipleBlockRequiresTheAction() throws Exception {
		setUp("Multiple Block");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLOCK));

		assertIgnored(multiBlock(OPPONENT, OTHER_OPPONENT));
		assertIgnored(new ClientCommandSetBlockTargetSelection(OPPONENT, BlockKind.BLOCK));
	}

	// pass and hand-over

	@Test
	void passWithoutTheBallIsIgnored() throws Exception {
		setUp(builder -> builder.withBallAt(7, 9));
		respond(Commands.selectPlayer(ACTOR, PlayerAction.PASS_MOVE));

		assertIgnored(Commands.pass(ACTOR, new FieldCoordinate(9, 9)));
		assertIgnored(Commands.selectPlayer(ACTOR, PlayerAction.PASS));
	}

	@Test
	void passNeedsTheActionAndATargetInRange() throws Exception {
		setUpWithBall();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));
		assertIgnored(Commands.pass(ACTOR, new FieldCoordinate(9, 9)));

		setUpWithBall();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.PASS_MOVE));
		assertIgnored(Commands.pass(ACTOR, null));
		assertIgnored(Commands.pass(ACTOR, new FieldCoordinate(-1, 7)));
		assertIgnored(Commands.pass(ACTOR, new FieldCoordinate(25, 7)));
		assertIgnored(Commands.selectPlayer(ACTOR, PlayerAction.HAIL_MARY_PASS));
	}

	@Test
	void hailMaryPassHasToEndOnThePitch() throws Exception {
		setUpWithBall("Hail Mary Pass");
		act(PlayerAction.HAIL_MARY_PASS);
		IStep step = step(StepId.INIT_PASSING);

		assertIgnored(step, Commands.pass(ACTOR, new FieldCoordinate(30, 7)), homeSession);
		assertIgnored(step, Commands.pass(ACTOR, null), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, Commands.pass(ACTOR, new FieldCoordinate(25, 7)), homeSession));
	}

	@Test
	void hailMaryAndBombRequireTheSkill() throws Exception {
		setUpWithBall();
		FieldCoordinate target = new FieldCoordinate(9, 9);
		for (PlayerAction action : Arrays.asList(PlayerAction.HAIL_MARY_PASS, PlayerAction.HAIL_MARY_BOMB,
			PlayerAction.THROW_BOMB)) {
			act(action);
			assertIgnored(step(StepId.INIT_PASSING), Commands.pass(ACTOR, target), homeSession);
		}
	}

	@Test
	void caughtBombMayBeThrownWithoutTheSkill() throws Exception {
		setUp();
		act(PlayerAction.THROW_BOMB);
		game.setTurnMode(TurnMode.BOMB_HOME);

		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step(StepId.INIT_PASSING), Commands.pass(ACTOR, new FieldCoordinate(9, 9)), homeSession));
	}

	@Test
	void handOverNeedsTheActionAndAnAdjacentCatcher() throws Exception {
		setUpWithBall();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.PASS_MOVE));
		assertIgnored(Commands.handOver(ACTOR, TEAM_MATE));

		setUpWithBall();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.HAND_OVER_MOVE));
		for (String catcher : Arrays.asList(FAR_TEAM_MATE, DOWNED_OPPONENT, ACTOR, UNKNOWN, null)) {
			assertIgnored(Commands.handOver(ACTOR, catcher));
		}
		act(PlayerAction.HAND_OVER);
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step(StepId.INIT_PASSING), Commands.handOver(ACTOR, TEAM_MATE), homeSession));
	}

	@Test
	void ballMayBeHandedToAnOpponent() throws Exception {
		setUpWithBall();
		act(PlayerAction.HAND_OVER);

		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step(StepId.INIT_PASSING), Commands.handOver(ACTOR, OPPONENT), homeSession));
	}

	@Test
	void dumpOffIsDecidedByTheCoachOfTheThrowerAndLimitedToQuickPasses() throws Exception {
		setUp(builder -> builder.withBallAt(8, 7));
		act(PlayerAction.BLOCK);
		game.setTurnMode(TurnMode.DUMP_OFF);
		game.setDefenderId(OPPONENT);
		game.setDefenderAction(PlayerAction.DUMP_OFF);
		game.setThrowerId(OPPONENT);
		game.setThrowerAction(PlayerAction.DUMP_OFF);
		IStep step = step(StepId.INIT_PASSING);

		FieldCoordinate quickPass = new FieldCoordinate(10, 7);
		FieldCoordinate longPass = new FieldCoordinate(17, 7);
		assertIgnored(step, Commands.pass(ACTOR, quickPass), homeSession);
		assertIgnored(step, Commands.pass(ACTOR, longPass.transform()), awaySession);
		assertIgnored(step, new ClientCommandActingPlayer(null, null, false), awaySession);
		assertIgnored(step, new ClientCommandActingPlayer(null, null, false), homeSession);

		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, Commands.pass(ACTOR, quickPass.transform()), awaySession));
		assertEquals(quickPass, game.getPassCoordinate());
	}

	// foul and gaze

	@Test
	void foulNeedsTheActionAndADownedAdjacentOpponent() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));
		assertIgnored(new ClientCommandFoul(ACTOR, DOWNED_OPPONENT, false));

		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.FOUL_MOVE));
		for (String target : Arrays.asList(OPPONENT, FAR_OPPONENT, TEAM_MATE, UNKNOWN, null)) {
			assertIgnored(new ClientCommandFoul(ACTOR, target, false));
		}
		act(PlayerAction.FOUL_MOVE);
		assertIgnored(step(StepId.INIT_MOVING), new ClientCommandFoul(ACTOR, OPPONENT, false), homeSession);
		assertIgnored(step(StepId.INIT_FOULING), new ClientCommandFoul(ACTOR, OPPONENT, false), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step(StepId.INIT_FOULING), new ClientCommandFoul(ACTOR, DOWNED_OPPONENT, false), homeSession));
	}

	@Test
	void gazeNeedsTheActionAndAnAdjacentOpponentWithTackleZones() throws Exception {
		setUp("Hypnotic Gaze");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));
		assertIgnored(new ClientCommandGaze(ACTOR, OPPONENT));

		setUp("Hypnotic Gaze");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.GAZE_MOVE));
		for (String victim : Arrays.asList(FAR_OPPONENT, DOWNED_OPPONENT, TEAM_MATE, UNKNOWN, null)) {
			assertIgnored(new ClientCommandGaze(ACTOR, victim));
			assertIgnored(step(StepId.INIT_MOVING), new ClientCommandGaze(ACTOR, victim), homeSession);
		}
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step(StepId.INIT_MOVING), new ClientCommandGaze(ACTOR, OPPONENT), homeSession));
	}

	// throw team-mate

	@Test
	void onlyAdjacentTeamMatesThatCanBeThrownArePickedUp() throws Exception {
		setUp("Throw Team-Mate");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.THROW_TEAM_MATE_MOVE));
		for (String teamMate : Arrays.asList(FAR_TEAM_MATE, OPPONENT, RESERVE, ACTOR, UNKNOWN, null)) {
			assertIgnored(Commands.pickUpTeamMate(ACTOR, teamMate));
		}
		assertIgnored(new ClientCommandThrowTeamMate(ACTOR, TEAM_MATE, true));
		assertIgnored(Commands.throwTeamMate(ACTOR, new FieldCoordinate(9, 9)));

		respond(Commands.pickUpTeamMate(ACTOR, TEAM_MATE));
		assertEquals(PlayerState.PICKED_UP, baseState(TEAM_MATE));

		assertIgnored(Commands.pickUpTeamMate(ACTOR, UNKNOWN));
		assertIgnored(Commands.throwTeamMate(ACTOR, new FieldCoordinate(-1, 7)));
	}

	@Test
	void choosingAnotherTeamMatePutsThePreviousOneDown() throws Exception {
		setUp("Throw Team-Mate");
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(FAR_TEAM_MATE), new FieldCoordinate(6, 6));
		act(PlayerAction.THROW_TEAM_MATE);
		IStep step = step(StepId.INIT_THROW_TEAM_MATE);
		PlayerState before = game.getFieldModel().getPlayerState(game.getPlayerById(TEAM_MATE));
		send(step, Commands.pickUpTeamMate(ACTOR, TEAM_MATE), homeSession);

		// the old state has to survive a restart of the server
		IStep restored = new StepFactory(state).forStepId(StepId.INIT_THROW_TEAM_MATE);
		restored.initFrom(game.getRules(), step.toJsonValue());
		send(restored, Commands.pickUpTeamMate(ACTOR, FAR_TEAM_MATE), homeSession);

		assertEquals(before, game.getFieldModel().getPlayerState(game.getPlayerById(TEAM_MATE)));
		assertEquals(PlayerState.PICKED_UP, baseState(FAR_TEAM_MATE));
	}

	@Test
	void changingTheActionWithAPickedUpTeamMateKeepsTheirPreviousState() throws Exception {
		setUp("Throw Team-Mate");
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(FAR_TEAM_MATE), new FieldCoordinate(6, 6));
		act(PlayerAction.THROW_TEAM_MATE);
		IStep step = step(StepId.INIT_THROW_TEAM_MATE);
		PlayerState before = game.getFieldModel().getPlayerState(game.getPlayerById(TEAM_MATE));
		send(step, Commands.pickUpTeamMate(ACTOR, TEAM_MATE), homeSession);

		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, Commands.selectPlayer(ACTOR, PlayerAction.THROW_TEAM_MATE_MOVE), homeSession));
		send(step, Commands.pickUpTeamMate(ACTOR, FAR_TEAM_MATE), homeSession);

		assertEquals(before, game.getFieldModel().getPlayerState(game.getPlayerById(TEAM_MATE)));
		assertEquals(PlayerState.PICKED_UP, baseState(FAR_TEAM_MATE));
	}

	@Test
	void pickedUpTeamMateOfAnOlderSaveIsPutDownStanding() throws Exception {
		setUp("Throw Team-Mate");
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(FAR_TEAM_MATE), new FieldCoordinate(6, 6));
		act(PlayerAction.THROW_TEAM_MATE);
		IStep step = step(StepId.INIT_THROW_TEAM_MATE);
		send(step, Commands.pickUpTeamMate(ACTOR, TEAM_MATE), homeSession);

		IStep restored = new StepFactory(state).forStepId(StepId.INIT_THROW_TEAM_MATE);
		restored.initFrom(game.getRules(), step.toJsonValue().asObject().remove("playerStateOld"));
		send(restored, Commands.pickUpTeamMate(ACTOR, FAR_TEAM_MATE), homeSession);

		assertEquals(PlayerState.STANDING, baseState(TEAM_MATE));
	}

	// punt

	@Test
	void puntOnlyAcceptsPuntSquaresOfTheActingCoach() throws Exception {
		setUpWithBall("Punt");
		act(PlayerAction.PUNT);
		IStep step = step(StepId.INIT_PUNT);
		step.start();

		assertIgnored(step, new ClientCommandFieldCoordinate(new FieldCoordinate(7, 8)), awaySession);
		assertIgnored(step, new ClientCommandFieldCoordinate(new FieldCoordinate(8, 8)), homeSession);
		assertIgnored(step, new ClientCommandPuntToCrowd(true), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, new ClientCommandFieldCoordinate(new FieldCoordinate(7, 8)), homeSession));
	}

	@Test
	void puntToTheCrowdIsAnsweredByTheActingCoachWhileAsked() throws Exception {
		setUp(builder -> builder.withBallAt(7, 0), "Punt");
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(ACTOR), new FieldCoordinate(7, 0));
		act(PlayerAction.PUNT);
		IStep step = step(StepId.INIT_PUNT);
		step.start();
		assertNotNull(game.getDialogParameter());

		assertIgnored(step, new ClientCommandPuntToCrowd(true), awaySession);
		assertIgnored(step, new ClientCommandFieldCoordinate(new FieldCoordinate(7, 1)), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP, send(step, new ClientCommandPuntToCrowd(true), homeSession));
	}

	@Test
	void puntSquareCanBeChosenAfterDecliningToPuntToTheCrowd() throws Exception {
		setUp(builder -> builder.withBallAt(7, 0), "Punt");
		game.getFieldModel().setPlayerCoordinate(game.getPlayerById(ACTOR), new FieldCoordinate(7, 0));
		act(PlayerAction.PUNT);
		IStep step = step(StepId.INIT_PUNT);
		step.start();

		send(step, new ClientCommandPuntToCrowd(false), homeSession);

		assertNull(game.getDialogParameter());
		assertIgnored(step, new ClientCommandPuntToCrowd(true), homeSession);
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(step, new ClientCommandFieldCoordinate(new FieldCoordinate(7, 1)), homeSession));
	}

	@Test
	void puntWithoutTheBallIsIgnored() throws Exception {
		setUp(builder -> builder.withBallAt(7, 9), "Punt");
		act(PlayerAction.PUNT);

		assertIgnored(step(StepId.INIT_PUNT), new ClientCommandFieldCoordinate(new FieldCoordinate(7, 8)), homeSession);
	}

	// keg

	@Test
	void kegIsOnlyThrownAtStandingOpponentsInRange() throws Exception {
		setUp("Beer Barrel Bash!");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.THROW_KEG));

		for (String target : Arrays.asList(FAR_OPPONENT, DOWNED_OPPONENT, TEAM_MATE, UNKNOWN, null)) {
			assertIgnored(new ClientCommandThrowKeg(target));
		}
		assertEquals(StepCommandStatus.EXECUTE_STEP,
			send(state.getCurrentStep(), new ClientCommandThrowKeg(OPPONENT), homeSession));
	}

	// blitz target

	@Test
	void blitzTargetIsSelectedByTheActingCoachOnly() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		IStep step = state.getCurrentStep();
		assertEquals(StepId.SELECT_BLITZ_TARGET, step.getId());

		assertIgnored(step, new ClientCommandTargetSelected(OPPONENT), awaySession);
		assertIgnored(step, new ClientCommandConfirm(), awaySession);
		assertIgnored(step, new ClientCommandUseTeamMatesWisdom(), awaySession);
		assertIgnored(step, new ClientCommandUseTeamMatesWisdom(), homeSession);
		for (String target : Arrays.asList(TEAM_MATE, DOWNED_OPPONENT, UNKNOWN, null)) {
			assertIgnored(new ClientCommandTargetSelected(target));
		}

		respond(new ClientCommandTargetSelected(OPPONENT));
		assertEquals(OPPONENT, game.getFieldModel().getTargetSelectionState().getSelectedPlayerId());
	}

	@Test
	void blitzMayBeCancelledBySelectingThePlayer() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));

		respond(new ClientCommandTargetSelected(ACTOR));

		assertEquals(StepId.INIT_SELECTING, state.getCurrentStep().getId());
		assertNull(game.getActingPlayer().getPlayerId());
		assertFalse(game.getTurnData().isBlitzUsed());
	}

	@Test
	void blitzSkillsRequireOwnership() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		assertIgnored(useSkill("Frenzied Rush"));

		setUp("Frenzied Rush");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.BLITZ_MOVE));
		IStep step = state.getCurrentStep();
		assertIgnored(step, useSkill("Frenzied Rush"), awaySession);
		respond(useSkill("Frenzied Rush"));
		respond(new ClientCommandTargetSelected(OPPONENT));
		assertTrue(game.getFieldModel().getTargetSelectionState().getUsedSkills().contains(skill("Frenzied Rush")));
	}

	// skills of the acting player

	@Test
	void skillsRequireOwnership() throws Exception {
		setUp();
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));

		assertIgnored(useSkill("Incorporeal"));
		assertIgnored(useSkill("\"Excuse Me, Are You a Zoat?\""));
		assertIgnored(useSkill("Gored By The Bull"));
		assertIgnored(useSkill("I'll Carry You"));
		assertIgnored(new ClientCommandUseSkill(null, true, ACTOR, null, false));
		assertIgnored(new ClientCommandUseTeamMatesWisdom());
		act(PlayerAction.MOVE);
		assertIgnored(step(StepId.INIT_MOVING), useSkill("Gored By The Bull"), homeSession);
		assertIgnored(step(StepId.INIT_MOVING), useSkill("I'll Carry You"), homeSession);
		assertIgnored(step(StepId.INIT_MOVING), new ClientCommandUseSkill(null, true, ACTOR, null, false), homeSession);
	}

	@Test
	void incorporealCanOnlyBeToggledBeforeMoving() throws Exception {
		setUp("Incorporeal");
		respond(Commands.selectPlayer(ACTOR, PlayerAction.MOVE));
		respond(useSkill("Incorporeal"));
		assertTrue(game.getPlayerById(ACTOR).hasActiveEnhancement(NamedProperties.canAvoidDodging));

		game.getActingPlayer().setCurrentMove(1);
		assertIgnored(new ClientCommandUseSkill(skill("Incorporeal"), false, ACTOR, null, false));

		game.getActingPlayer().setCurrentMove(0);
		respond(new ClientCommandUseSkill(skill("Incorporeal"), false, ACTOR, null, false));
		assertFalse(game.getPlayerById(ACTOR).hasActiveEnhancement(NamedProperties.canAvoidDodging));
	}

	private void act(PlayerAction action) {
		game.getActingPlayer().setPlayerId(ACTOR);
		game.getActingPlayer().setPlayerAction(action);
	}

	private int baseState(String playerId) {
		return game.getFieldModel().getPlayerState(game.getPlayerById(playerId)).getBase();
	}

	private ClientCommandSynchronousMultiBlock multiBlock(String... targets) {
		PlayerState standing = new PlayerState(PlayerState.STANDING).changeActive(true);
		return new ClientCommandSynchronousMultiBlock(Arrays.asList(Arrays.stream(targets)
			.map(target -> new BlockTarget(target, BlockKind.BLOCK, standing)).toArray(BlockTarget[]::new)));
	}

	private Skill skill(String name) {
		return game.<SkillFactory>getFactory(FactoryType.Factory.SKILL).forName(name);
	}

	private ClientCommandUseSkill useSkill(String name) {
		assertNotNull(skill(name), name);
		return new ClientCommandUseSkill(skill(name), true, ACTOR, null, false);
	}

	private IStep step(StepId stepId, StepParameter... parameters) {
		StepParameterSet parameterSet = new StepParameterSet();
		parameterSet.add(StepParameter.from(StepParameterKey.GOTO_LABEL_ON_END, "end"));
		Arrays.stream(parameters).forEach(parameterSet::add);
		return new StepFactory(state).create(stepId, null, parameterSet);
	}

	private void respond(NetCommand command) {
		StepEngine.respond(state, command, homeSession);
	}

	private StepCommandStatus send(IStep step, NetCommand command, Session session) {
		return step.handleCommand(new ReceivedCommand(command, session));
	}

	private void assertIgnored(NetCommand command) {
		IStep step = state.getCurrentStep();
		assertIgnored(step, command, homeSession);
		assertSame(step, state.getCurrentStep());
	}

	private void assertIgnored(IStep step, NetCommand command, Session session) {
		String gameBefore = game.toJsonValue().toString();
		String stepBefore = step.toJsonValue().toString();
		String description = step.getId().getName() + " " + command.toJsonValue();
		assertEquals(StepCommandStatus.UNHANDLED_COMMAND, send(step, command, session), description);
		assertEquals(gameBefore, game.toJsonValue().toString(), description);
		assertEquals(stepBefore, step.toJsonValue().toString(), description);
	}
}
