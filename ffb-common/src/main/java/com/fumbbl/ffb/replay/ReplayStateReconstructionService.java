package com.fumbbl.ffb.replay;

import com.fumbbl.ffb.FactoryManager;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.PlayerType;
import com.fumbbl.ffb.SendToBoxReason;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.dialog.DialogCoinChoiceParameter;
import com.fumbbl.ffb.dialog.DialogStartGameParameter;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.inducement.Inducement;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.GameResult;
import com.fumbbl.ffb.model.InducementSet;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.PlayerResult;
import com.fumbbl.ffb.model.RosterPlayer;
import com.fumbbl.ffb.model.RosterPosition;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.TeamResult;
import com.fumbbl.ffb.model.ZappedPlayer;
import com.fumbbl.ffb.model.change.ModelChangeId;
import com.fumbbl.ffb.model.skill.SkillUsageType;
import com.fumbbl.ffb.net.commands.ServerCommand;
import com.fumbbl.ffb.net.commands.ServerCommandAddPlayer;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.net.commands.ServerCommandRemovePlayer;
import com.fumbbl.ffb.net.commands.ServerCommandUnzapPlayer;
import com.fumbbl.ffb.net.commands.ServerCommandZapPlayer;
import com.fumbbl.ffb.util.UtilBox;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rebuilds the state a game had at an earlier point in time from its latest state and the commands sent to the clients.
 * <p>
 * The teams, players and commands passed in are reused and changed, so callers that still need them have to provide
 * copies.
 */
public class ReplayStateReconstructionService {

	private static final Set<ModelChangeId> PLAYER_MARKER_CHANGES = Collections.unmodifiableSet(
		EnumSet.of(ModelChangeId.FIELD_MODEL_ADD_PLAYER_MARKER, ModelChangeId.FIELD_MODEL_REMOVE_PLAYER_MARKER));

	/**
	 * Creates the state of the game before the first command.
	 */
	public Game createBaseline(Game sourceGame, IFactorySource applicationSource, FactoryManager factoryManager) {
		Game game = new Game(applicationSource, factoryManager);
		game.setId(sourceGame.getId());
		game.setTurnTime(sourceGame.getTurnTime());
		game.setGameTime(sourceGame.getGameTime());
		game.setHomePlaying(true);
		game.setTurnMode(TurnMode.START_GAME);
		game.setDialogParameter(new DialogStartGameParameter());
		game.getFieldModel().setWeather(Weather.NICE);
		game.getOptions().init(sourceGame.getOptions());
		GameResult sourceResult = sourceGame.getGameResult();
		addTeam(game, sourceGame.getTeamHome(), sourceResult.getTeamResultHome(), true);
		addTeam(game, sourceGame.getTeamAway(), sourceResult.getTeamResultAway(), false);
		IFactorySource gameSource = sourceGame.getRules().forContext(FactoryType.FactoryContext.GAME);
		game.getTurnDataHome().getInducementSet().initFrom(gameSource, new InducementSet().toJsonValue());
		game.getTurnDataAway().getInducementSet().initFrom(gameSource, new InducementSet().toJsonValue());
		game.initializeRules();
		return game;
	}

	/**
	 * Creates the state of the game after the given number of commands.
	 */
	public Game reconstruct(Game sourceGame, List<ServerCommand> commands, int position,
		IFactorySource applicationSource, FactoryManager factoryManager) {
		Game game = createBaseline(sourceGame, applicationSource, factoryManager);
		removePlayersAddedLater(game, commands, position);
		for (ServerCommand command : commands.subList(0, position)) {
			apply(game, command);
		}
		return game;
	}

	/**
	 * Inducements known before the coin toss are part of the command log twice, so usages have to be reset.
	 */
	public void resetInducementsOnCoinChoice(Game game, ServerCommand command) {
		if (command instanceof ServerCommandModelSync
			&& Arrays.stream(((ServerCommandModelSync) command).getModelChanges().getChanges())
			.anyMatch(change -> change.getChangeId() == ModelChangeId.GAME_SET_DIALOG_PARAMETER
				&& change.getValue() instanceof DialogCoinChoiceParameter)) {
			reset(game.getTurnDataAway().getInducementSet());
			reset(game.getTurnDataHome().getInducementSet());
		}
	}

	private void reset(InducementSet inducementSet) {
		inducementSet.getInducementMapping().forEach((type, inducement) ->
			inducementSet.addInducement(new Inducement(type, inducement.getValue())));
	}

	private void addTeam(Game game, Team team, TeamResult sourceResult, boolean homeTeam) {
		FieldModel fieldModel = game.getFieldModel();
		if (homeTeam) {
			fieldModel.remove(game.getTeamHome());
			game.setTeamHome(team);
		} else {
			fieldModel.remove(game.getTeamAway());
			game.setTeamAway(team);
		}
		for (Player<?> currentPlayer : team.getPlayers()) {
			Player<?> player = currentPlayer;
			if (currentPlayer instanceof ZappedPlayer) {
				player = ((ZappedPlayer) currentPlayer).getOriginalPlayer();
				team.addPlayer(player);
			}
			// remove mercs and raised players, they will be added via command later
			PlayerType playerType = player.getPlayerType();
			if ((playerType == null) || (playerType == PlayerType.MERCENARY)
				|| (playerType == PlayerType.RAISED_FROM_DEAD)) {
				fieldModel.remove(player);
				team.removePlayer(player);
			} else {
				PlayerResult playerResult = game.getGameResult().getPlayerResult(player);
				if (player.getRecoveringInjury() != null) {
					fieldModel.setPlayerState(player, new PlayerState(PlayerState.MISSING));
					playerResult.setSendToBoxReason(SendToBoxReason.MNG);
				} else {
					fieldModel.setPlayerState(player, new PlayerState(PlayerState.RESERVE));
				}
				playerResult.setSeriousInjury(null);
				playerResult.setSeriousInjuryDecay(null);
				player.getEnhancementSources().forEach(player::removeEnhancements);
				for (SkillUsageType skillUsageType : SkillUsageType.values()) {
					player.resetUsedSkills(skillUsageType, game);
				}
				playerResult.setCurrentSpps(sourceResult.getPlayerResult(player).getCurrentSpps());
				UtilBox.putPlayerIntoBox(game, player);
			}
		}
	}

	private void removePlayersAddedLater(Game game, List<ServerCommand> commands, int position) {
		Set<String> addedLater = new HashSet<>();
		for (int i = commands.size() - 1; i >= 0; i--) {
			if (commands.get(i) instanceof ServerCommandAddPlayer) {
				Player<?> player = ((ServerCommandAddPlayer) commands.get(i)).getPlayer();
				if (i >= position) {
					// other players are only changed by this command, e.g. if an admin adds a skill
					if (player.getPlayerType() == PlayerType.PLAGUE_RIDDEN
						|| player.getPlayerType() == PlayerType.RAISED_FROM_DEAD) {
						addedLater.add(player.getId());
					}
				} else {
					addedLater.remove(player.getId());
				}
			}
		}
		addedLater.forEach(playerId -> removePlayer(game, playerId));
	}

	private void apply(Game game, ServerCommand command) {
		switch (command.getId()) {
			case SERVER_MODEL_SYNC:
				((ServerCommandModelSync) command).getModelChanges().applyTo(game, PLAYER_MARKER_CHANGES);
				resetInducementsOnCoinChoice(game, command);
				break;
			case SERVER_ADD_PLAYER:
				addPlayer(game, (ServerCommandAddPlayer) command);
				break;
			case SERVER_REMOVE_PLAYER:
				removePlayer(game, ((ServerCommandRemovePlayer) command).getPlayerId());
				break;
			case SERVER_ZAP_PLAYER:
				zapPlayer(game, (ServerCommandZapPlayer) command);
				break;
			case SERVER_UNZAP_PLAYER:
				unzapPlayer(game, (ServerCommandUnzapPlayer) command);
				break;
			default:
				break;
		}
	}

	private void addPlayer(Game game, ServerCommandAddPlayer command) {
		Team team = game.getTeamHome().getId().equals(command.getTeamId()) ? game.getTeamHome() : game.getTeamAway();
		RosterPlayer addedPlayer = command.getPlayer();
		Player<?> player = team.getPlayerById(addedPlayer.getId());
		if (player == null) {
			team.addPlayer(addedPlayer);
			RosterPosition rosterPosition = team.getRoster().getPositionById(addedPlayer.getPositionId());
			addedPlayer.updatePosition(rosterPosition, game.getRules(), game.getId());
			player = addedPlayer;
		} else if (player instanceof RosterPlayer) {
			player.init(addedPlayer, game.getRules());
		} else {
			return;
		}

		game.getFieldModel().setPlayerState(player, command.getPlayerState());
		UtilBox.putPlayerIntoBox(game, player);

		PlayerResult playerResult = game.getGameResult().getPlayerResult(player);
		playerResult.setSendToBoxReason(command.getSendToBoxReason());
		playerResult.setSendToBoxTurn(command.getSendToBoxTurn());
		playerResult.setSendToBoxHalf(command.getSendToBoxHalf());
	}

	private void removePlayer(Game game, String playerId) {
		Player<?> player = game.getPlayerById(playerId);
		if (player == null) {
			return;
		}
		game.getFieldModel().remove(player);
		game.getFieldModel().setPlayerState(player, null);
		if (game.getTeamHome().hasPlayer(player)) {
			game.getTeamHome().removePlayer(player);
			game.getGameResult().getTeamResultHome().removePlayerResult(player);
		}
		if (game.getTeamAway().hasPlayer(player)) {
			game.getTeamAway().removePlayer(player);
			game.getGameResult().getTeamResultAway().removePlayerResult(player);
		}
	}

	private void zapPlayer(Game game, ServerCommandZapPlayer command) {
		Team team = game.getTeamById(command.getTeamId());
		Player<?> player = team.getPlayerById(command.getPlayerId());
		if (player instanceof RosterPlayer) {
			ZappedPlayer zappedPlayer = new ZappedPlayer();
			zappedPlayer.init((RosterPlayer) player, game.getRules());
			team.addPlayer(zappedPlayer);
		}
	}

	private void unzapPlayer(Game game, ServerCommandUnzapPlayer command) {
		Team team = game.getTeamById(command.getTeamId());
		Player<?> player = team.getPlayerById(command.getPlayerId());
		if (player instanceof ZappedPlayer) {
			team.addPlayer(((ZappedPlayer) player).getOriginalPlayer());
		}
	}
}
