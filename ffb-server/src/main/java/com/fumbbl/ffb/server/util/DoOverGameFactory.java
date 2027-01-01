package com.fumbbl.ffb.server.util;

import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FantasyFootballException;
import com.fumbbl.ffb.GameStatus;
import com.fumbbl.ffb.LeaderState;
import com.fumbbl.ffb.RulesCollection;
import com.fumbbl.ffb.inducement.bb2025.Prayer;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.TurnData;
import com.fumbbl.ffb.model.ZappedPlayer;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.net.NetCommandFactory;
import com.fumbbl.ffb.net.commands.ServerCommand;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.replay.DoOverPositionService;
import com.fumbbl.ffb.replay.ReplayStateReconstructionService;
import com.fumbbl.ffb.report.IReport;
import com.fumbbl.ffb.report.ReportId;
import com.fumbbl.ffb.report.ReportList;
import com.fumbbl.ffb.report.mixed.ReportTentaclesShadowingRoll;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameStartMode;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.PrayerState;
import com.fumbbl.ffb.server.factory.SequenceGeneratorFactory;
import com.fumbbl.ffb.server.step.generator.Select;
import com.fumbbl.ffb.server.step.generator.SequenceGenerator;
import com.fumbbl.ffb.skill.bb2025.Shadowing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Creates a test game from the state another game had at an earlier point in time.
 */
public class DoOverGameFactory {

	private final FantasyFootballServer server;

	public DoOverGameFactory(FantasyFootballServer server) {
		this.server = server;
	}

	/**
	 * Creates the game and adds it to the game cache. It is ready to be continued by starting its next step.
	 *
	 * @param replayedGame game to continue, must not be in use as its content is changed
	 * @param position     number of commands of the replayed game that make up the state of the new one
	 * @throws FantasyFootballException if the game can not be continued from this position
	 */
	public GameState create(GameState replayedGame, int position, String homeCoach, String awayCoach) {
		if (!isSupported(replayedGame.getGame())) {
			throw new FantasyFootballException("Do Over does not support the rules of game " + replayedGame.getId());
		}

		List<ServerCommand> commands = Arrays.asList(replayedGame.getGameLog().getServerCommands());
		if (!new DoOverPositionService().isValidPosition(commands, position)) {
			throw new FantasyFootballException(
				"Game " + replayedGame.getId() + " can not be continued from position " + position);
		}

		// reconstructing the state changes players contained in the commands
		List<JsonValue> commandValues = new ArrayList<>();
		commands.subList(0, position).forEach(command -> commandValues.add(command.toJsonValue()));

		Game reconstructedGame = new ReplayStateReconstructionService().reconstruct(replayedGame.getGame(), commands,
			position, server.getFactorySource(), server.getFactoryManager());
		prepare(reconstructedGame, homeCoach, awayCoach);

		GameState gameState = server.getGameCache().createGameState(GameStartMode.START_TEST_GAME);
		try {
			init(gameState, reconstructedGame, commandValues);
		} catch (RuntimeException exception) {
			server.getGameCache().closeGame(gameState.getId());
			throw exception;
		}
		return gameState;
	}

	private boolean isSupported(Game game) {
		return game.getOptions().getRulesVersion() == RulesCollection.Rules.BB2025;
	}

	private void prepare(Game game, String homeCoach, String awayCoach) {
		game.setTesting(true);
		game.setScheduled(null);
		game.setStarted(new Date());
		game.setFinished(null);
		game.setGameTime(0);
		game.setTurnTime(0);
		game.setDialogParameter(null);
		game.setTimeoutPossible(false);
		game.setTimeoutEnforced(false);
		game.setConcessionPossible(true);
		game.setConcededLegally(false);
		game.setAdminMode(false);
		game.getTeamHome().setCoach(homeCoach);
		game.getTeamAway().setCoach(awayCoach);
		Arrays.stream(game.getFieldModel().getFieldMarkers()).forEach(game.getFieldModel()::remove);
	}

	private void init(GameState gameState, Game reconstructedGame, List<JsonValue> commandValues) {
		reconstructedGame.setId(gameState.getId());

		// skills and positions still belong to the rules of the replayed game, reading the game again replaces them
		Game game = new Game(server.getFactorySource(), server.getFactoryManager());
		game.initFrom(server.getFactorySource(), reconstructedGame.toJsonValue());
		gameState.setGame(game);
		gameState.initRulesDependentMembers();
		gameState.setDoOver(true);

		NetCommandFactory commandFactory = new NetCommandFactory(server.getFactorySource());
		for (JsonValue commandValue : commandValues) {
			ServerCommand command = (ServerCommand) commandFactory.forJsonValue(game.getRules(), commandValue);
			command.setCommandNr(gameState.generateCommandNr());
			gameState.getGameLog().add(command);
		}

		restoreServerState(gameState);
		UtilSkillBehaviours.registerBehaviours(game, server.getDebugLog());

		SequenceGeneratorFactory generatorFactory = game.getFactory(FactoryType.Factory.SEQUENCE_GENERATOR);
		((Select) generatorFactory.forName(SequenceGenerator.Type.Select.name()))
			.pushSequence(new Select.SequenceParams(gameState, true));

		gameState.fetchChanges(); // clients receive the complete model
		gameState.setStatus(GameStatus.ACTIVE);
		server.getGameCache().queueDbUpdate(gameState, true);
	}

	/**
	 * Restores data that is not part of the model sent to the clients as far as it can be derived from there.
	 */
	private void restoreServerState(GameState gameState) {
		Game game = gameState.getGame();
		Set<String> teamsWithAdditionalAssist = new HashSet<>();
		for (Team team : new Team[]{game.getTeamHome(), game.getTeamAway()}) {
			TurnData turnData = team == game.getTeamHome() ? game.getTurnDataHome() : game.getTurnDataAway();
			restorePrayers(gameState, team, turnData);
			if (turnData.getCheeringFansBlockAssist() > 0) {
				teamsWithAdditionalAssist.add(team.getId());
			}
			for (Player<?> player : team.getPlayers()) {
				if (player instanceof ZappedPlayer) {
					gameState.addZappedPlayer(player);
				}
				if (turnData.getLeaderState() != LeaderState.NONE
					&& player.isUsed(NamedProperties.grantsTeamReRollWhenOnPitch)) {
					gameState.addLeader(player);
				}
			}
		}
		gameState.setTeamIdsAdditionalAssist(teamsWithAdditionalAssist);
		restoreShadowers(gameState);
	}

	private void restorePrayers(GameState gameState, Team team, TurnData turnData) {
		PrayerState prayerState = gameState.getPrayerState();
		for (com.fumbbl.ffb.inducement.Prayer activePrayer : turnData.getInducementSet().getPrayers()) {
			if (!(activePrayer instanceof Prayer)) {
				continue;
			}
			switch ((Prayer) activePrayer) {
				case FRIENDS_WITH_THE_REF:
					prayerState.addFriendsWithRef(team);
					break;
				case FOULING_FRENZY:
					prayerState.addFoulingFrenzy(team);
					break;
				case UNDER_SCRUTINY:
					prayerState.addUnderScrutiny(gameState.getGame().getOtherTeam(team));
					break;
				case FAN_INTERACTION:
					prayerState.addFanInteraction(team);
					break;
				case MOLES_UNDER_THE_PITCH:
					prayerState.addMolesUnderThePitch(team);
					break;
				case PERFECT_PASSING:
					prayerState.addGetAdditionalCompletionSpp(team);
					break;
				case DAZZLING_CATCHING:
					prayerState.addGetAdditionalCatchesSpp(team);
					break;
				default:
					break;
			}
		}
	}

	/**
	 * Players can only use shadowing once per turn, so the attempts since the last turn ended are needed.
	 */
	private void restoreShadowers(GameState gameState) {
		ServerCommand[] commands = gameState.getGameLog().getServerCommands();
		for (int i = commands.length - 1; i >= 0; i--) {
			if (!(commands[i] instanceof ServerCommandModelSync)) {
				continue;
			}
			ReportList reportList = ((ServerCommandModelSync) commands[i]).getReportList();
			if (reportList.hasReport(ReportId.TURN_END)) {
				return;
			}
			for (IReport report : reportList.getReports()) {
				if (report instanceof ReportTentaclesShadowingRoll
					&& ((ReportTentaclesShadowingRoll) report).getSkill() instanceof Shadowing) {
					gameState.addShadower(((ReportTentaclesShadowingRoll) report).getDefenderId());
				}
			}
		}
	}
}
