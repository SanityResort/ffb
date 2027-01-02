package com.fumbbl.ffb.server.step.bb2025.kickoff;

import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.IDialogParameter;
import com.fumbbl.ffb.PlayerChoiceMode;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.RulesCollection;
import com.fumbbl.ffb.SoundId;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogPlayerChoiceParameter;
import com.fumbbl.ffb.dialog.DialogUseInducementParameter;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.factory.MechanicsFactory;
import com.fumbbl.ffb.inducement.InducementType;
import com.fumbbl.ffb.inducement.Usage;
import com.fumbbl.ffb.json.UtilJson;
import com.fumbbl.ffb.mechanics.Mechanic;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.InducementSet;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.net.commands.ClientCommandUseInducement;
import com.fumbbl.ffb.report.bb2025.ReportDwarfenWisdomRoll;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.IServerJsonOption;
import com.fumbbl.ffb.server.mechanic.SetupMechanic;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.step.StepCommandStatus;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.server.step.StepParameterSet;
import com.fumbbl.ffb.server.util.UtilServerDialog;
import com.fumbbl.ffb.server.util.UtilServerInducementUse;
import com.fumbbl.ffb.server.util.bb2025.DialogAddresseeService;
import com.fumbbl.ffb.util.UtilBox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@RulesCollection(RulesCollection.Rules.BB2025)
public class StepDwarfenWisdom extends AbstractSetupStep {

	public static class StepState {
		public boolean confirmed;
		public boolean endTurn;
		public boolean handleReceivingTeam;
		public int roll;
		public int allowedAmount;
		public String teamId;
	}

	private final DialogAddresseeService dialogAddresseeService = new DialogAddresseeService();
	private final StepState state;
	private InducementType selectedInducementType;
	private final Map<String, FieldCoordinate> playersAtCoordinates = new HashMap<>();
	private final List<Player<?>> selectedPlayers = new ArrayList<>();
	private final List<Player<?>> eligiblePlayers = new ArrayList<>();

	public StepDwarfenWisdom(GameState pGameState) {
		super(pGameState);
		state = new StepState();
	}

	@Override
	public void start() {
		executeStep();
	}

	@Override
	public StepId getId() {
		return StepId.DWARFEN_WISDOM;
	}

	@Override
	public void init(StepParameterSet pParameterSet) {
		super.init(pParameterSet);
		if (pParameterSet != null) {
			for (StepParameter parameter : pParameterSet.values()) {
				if (parameter.getKey() == StepParameterKey.HANDLE_RECEIVING_TEAM) {
					state.handleReceivingTeam = (boolean) parameter.getValue();
				}
			}
		}
	}

	@Override
	public StepCommandStatus handleCommand(ReceivedCommand pReceivedCommand) {
		StepCommandStatus commandStatus = super.handleCommand(pReceivedCommand);
		if (commandStatus == StepCommandStatus.UNHANDLED_COMMAND) {
			switch (pReceivedCommand.getId()) {
				case CLIENT_USE_INDUCEMENT:
					commandStatus = handleUseInducement(pReceivedCommand);
					break;
				case CLIENT_END_TURN:
					if (endTurnCommandValidator.isValid(getGameState(), pReceivedCommand, TurnMode.DWARFEN_WISDOM)) {
						applyPlayerCoordinates(pReceivedCommand, selectedPlayers::contains);
						state.endTurn = true;
						commandStatus = StepCommandStatus.EXECUTE_STEP;
					}
					break;
				case CLIENT_SETUP_PLAYER:
					if (getGameState().getGame().getTurnMode() == TurnMode.DWARFEN_WISDOM) {
						commandStatus = setupPlayer(pReceivedCommand, selectedPlayers::contains);
					} else {
						commandStatus = rejectSetupPlayer(pReceivedCommand, "no players were selected to be set up again");
					}
					break;
				case CLIENT_PLAYER_CHOICE:
					commandStatus = handlePlayerChoice(pReceivedCommand);
					break;
				default:
					break;
			}
		}
		if (commandStatus == StepCommandStatus.EXECUTE_STEP) {
			executeStep();
		}
		return commandStatus;
	}

	private StepCommandStatus handleUseInducement(ReceivedCommand receivedCommand) {
		if (state.confirmed) {
			reject(receivedCommand, "the use of the inducement was already decided");
			return StepCommandStatus.UNHANDLED_COMMAND;
		}
		IDialogParameter dialogParameter = getGameState().getGame().getDialogParameter();
		if (!(dialogParameter instanceof DialogUseInducementParameter)
			|| !dialogAddresseeService.isFromAddressee(getGameState(), receivedCommand)) {
			reject(receivedCommand, "no inducement is offered to this coach");
			return StepCommandStatus.UNHANDLED_COMMAND;
		}
		ClientCommandUseInducement useInducementCommand = (ClientCommandUseInducement) receivedCommand.getCommand();
		InducementType inducementType = useInducementCommand.getInducementType();
		boolean declined = inducementType == null && useInducementCommand.getCard() == null;
		if (!declined && !Arrays.asList(((DialogUseInducementParameter) dialogParameter).getInducementTypes())
			.contains(inducementType)) {
			reject(receivedCommand, "a different inducement is offered");
			return StepCommandStatus.UNHANDLED_COMMAND;
		}
		selectedInducementType = inducementType;
		state.confirmed = true;
		return StepCommandStatus.EXECUTE_STEP;
	}

	private StepCommandStatus handlePlayerChoice(ReceivedCommand receivedCommand) {
		Game game = getGameState().getGame();
		if (!selectedPlayers.isEmpty()) {
			reject(receivedCommand, "players were already selected");
			return StepCommandStatus.UNHANDLED_COMMAND;
		}
		Optional<List<String>> selection = offeredPlayerChoiceService.findSelection(getGameState(), receivedCommand,
			PlayerChoiceMode.DWARFEN_WISDOM);
		if (!selection.isPresent()) {
			reject(receivedCommand, "this selection is not offered to this coach");
			return StepCommandStatus.UNHANDLED_COMMAND;
		}
		selection.get().stream().map(game::getPlayerById).forEach(selectedPlayers::add);
		game.setTurnMode(TurnMode.DWARFEN_WISDOM);
		return StepCommandStatus.EXECUTE_STEP;
	}

	private void executeStep() {
		Game game = getGameState().getGame();

		if (game.getTurnMode() == TurnMode.DWARFEN_WISDOM) {
			if (state.endTurn) {
				state.endTurn = false;
				getResult().setSound(SoundId.DING);

				MechanicsFactory factory = game.getFactory(FactoryType.Factory.MECHANIC);
				SetupMechanic mechanic = (SetupMechanic) factory.forName(Mechanic.Type.SETUP.name());

				List<Player<?>> movedPlayers = playersAtCoordinates.keySet().stream()
					.map(game::getPlayerById)
					.filter(player -> !game.getFieldModel().getPlayerCoordinate(player)
						.equals(playersAtCoordinates.get(player.getId())))
					.collect(Collectors.toList());

				if (validDwarfenWisdom(movedPlayers) && mechanic.checkSetup(getGameState(), game.isHomePlaying())) {
					leave(game);
				}
			} else {
				Team actingTeam = game.getTeamById(state.teamId);
				if (!UtilServerInducementUse.useInducement(getGameState(), actingTeam, selectedInducementType, 1)) {
					leave(game);
					return;
				}
				for (Player<?> player : actingTeam.getPlayers()) {
					FieldCoordinate fieldCoordinate = game.getFieldModel().getPlayerCoordinate(player);
					if (FieldCoordinateBounds.FIELD.isInBounds(fieldCoordinate)) {
						if (selectedPlayers.contains(player)) {
							game.getFieldModel().setPlayerState(player,
								game.getFieldModel().getPlayerState(player).changeBase(PlayerState.RESERVE));
							UtilBox.putPlayerIntoBox(game, player);
						} else {
							game.getFieldModel().setPlayerState(player,
								game.getFieldModel().getPlayerState(player).changeActive(false));
						}
					}
				}
			}
			return;
		}

		if (state.teamId == null) {
			state.teamId = dwarfenWisdomTeam(game).getId();
		}
		Team team = game.getTeamById(state.teamId);
		InducementSet inducementSet = game.getTeamHome().getId().equals(team.getId())
			? game.getTurnDataHome().getInducementSet()
			: game.getTurnDataAway().getInducementSet();
		Optional<InducementType> wisdomType = inducementSet.getInducementTypes().stream()
			.filter(type -> type.hasUsage(Usage.RESETUP_D3_PLAYERS) && inducementSet.hasUsesLeft(type))
			.findFirst();

		if (!wisdomType.isPresent()) {
			getResult().setNextAction(StepAction.NEXT_STEP);
			return;
		}

		if (!state.confirmed) {
			if (state.handleReceivingTeam) {
				game.setHomePlaying(!game.isHomePlaying());
			}
			game.setDialogParameter(new DialogUseInducementParameter(team.getId(), new InducementType[]{wisdomType.get()}));
			getResult().setNextAction(StepAction.CONTINUE);
			return;
		}

		if (selectedInducementType == null) {
			if (state.handleReceivingTeam) {
				game.setHomePlaying(!game.isHomePlaying());
			}
			getResult().setNextAction(StepAction.NEXT_STEP);
			return;
		}

		eligiblePlayers.clear();
		selectedPlayers.clear();
		playersAtCoordinates.clear();

		for (Player<?> player : team.getPlayers()) {
			FieldCoordinate fieldCoordinate = game.getFieldModel().getPlayerCoordinate(player);
			if (FieldCoordinateBounds.FIELD.isInBounds(fieldCoordinate)) {
				eligiblePlayers.add(player);
				playersAtCoordinates.put(player.getId(), fieldCoordinate);
			}  else {
				PlayerState playerState = game.getFieldModel().getPlayerState(player);
				if (playerState.getBase() == PlayerState.RESERVE) {
					game.getFieldModel().setPlayerState(player, playerState.changeBase(PlayerState.PRONE));
				}
			}
		}

		if (eligiblePlayers.isEmpty()) {
			leave(game);
			return;
		}

		state.roll = getGameState().getDiceRoller().rollDice(3);
		state.allowedAmount = Math.min(state.roll, eligiblePlayers.size());
		getResult().addReport(new ReportDwarfenWisdomRoll(state.teamId, state.roll, state.allowedAmount));

		UtilServerDialog.showDialog(getGameState(),
			new DialogPlayerChoiceParameter(team.getId(), PlayerChoiceMode.DWARFEN_WISDOM,
				eligiblePlayers.stream().map(Player::getId).toArray(String[]::new), null, state.allowedAmount, 1),
				false);
	}

	private boolean validDwarfenWisdom(List<Player<?>> movedPlayers) {
		boolean tooManyPlayersMoved = movedPlayers.size() > state.allowedAmount;
		movedPlayers.removeAll(selectedPlayers);
		return !tooManyPlayersMoved && movedPlayers.isEmpty();
	}

	private void leave(Game game) {
		Team team = game.getTeamById(state.teamId);
		for (Player<?> player : team.getPlayers()) {
			PlayerState playerState = game.getFieldModel().getPlayerState(player);
			if (playerState.getBase() == PlayerState.PRONE) {
				game.getFieldModel().setPlayerState(player, playerState.changeBase(PlayerState.RESERVE));
			} else if (eligiblePlayers.contains(player) && !selectedPlayers.contains(player) && !playerState.isActive()) {
				// players not selected for re-setup were deactivated to lock them in place, restore them for kickoff events
				game.getFieldModel().setPlayerState(player, playerState.changeActive(true));
			}
		}

		game.setTurnMode(TurnMode.KICKOFF);

		if (state.handleReceivingTeam) {
			game.setHomePlaying(!game.isHomePlaying());
		}

		UtilServerDialog.hideDialog(getGameState());
		getResult().setNextAction(StepAction.NEXT_STEP);
	}

	private Team dwarfenWisdomTeam(Game game) {
		if (state.handleReceivingTeam) {
			return game.isHomePlaying() ? game.getTeamAway() : game.getTeamHome();
		}
		return game.isHomePlaying() ? game.getTeamHome() : game.getTeamAway();
	}

	@Override
	public JsonObject toJsonValue() {
		JsonObject jsonObject = super.toJsonValue();
		IServerJsonOption.CONFIRMED.addTo(jsonObject, state.confirmed);
		IServerJsonOption.END_TURN.addTo(jsonObject, state.endTurn);
		IServerJsonOption.HANDLE_RECEIVING_TEAM.addTo(jsonObject, state.handleReceivingTeam);
		IServerJsonOption.ROLL.addTo(jsonObject, state.roll);
		IServerJsonOption.NR_OF_PLAYERS_ALLOWED.addTo(jsonObject, state.allowedAmount);
		IServerJsonOption.TEAM_ID.addTo(jsonObject, state.teamId);
		IServerJsonOption.INDUCEMENT_TYPE.addTo(jsonObject, selectedInducementType);
		IServerJsonOption.PLAYERS_AT_COORDINATES.addTo(jsonObject, playersAtCoordinates);
		IServerJsonOption.PLAYER_IDS_SELECTED.addTo(jsonObject,
			selectedPlayers.stream().map(Player::getId).collect(Collectors.toList()));
		IServerJsonOption.ELIGIBLE_PLAYER_IDS.addTo(jsonObject,
			eligiblePlayers.stream().map(Player::getId).collect(Collectors.toList()));
		return jsonObject;
	}

	@Override
	public StepDwarfenWisdom initFrom(IFactorySource source, JsonValue jsonValue) {
		super.initFrom(source, jsonValue);
		JsonObject jsonObject = UtilJson.toJsonObject(jsonValue);
		state.confirmed = IServerJsonOption.CONFIRMED.getFrom(source, jsonObject);
		state.endTurn = IServerJsonOption.END_TURN.getFrom(source, jsonObject);
		state.handleReceivingTeam = IServerJsonOption.HANDLE_RECEIVING_TEAM.getFrom(source, jsonObject);
		state.roll = IServerJsonOption.ROLL.getFrom(source, jsonObject);
		state.allowedAmount = IServerJsonOption.NR_OF_PLAYERS_ALLOWED.getFrom(source, jsonObject);
		state.teamId = IServerJsonOption.TEAM_ID.getFrom(source, jsonObject);
		selectedInducementType = (InducementType) IServerJsonOption.INDUCEMENT_TYPE.getFrom(source, jsonObject);
		playersAtCoordinates.putAll(IServerJsonOption.PLAYERS_AT_COORDINATES.getFrom(source, jsonObject));
		Arrays.stream(IServerJsonOption.PLAYER_IDS_SELECTED.getFrom(source, jsonObject))
			.map(id -> getGameState().getGame().getPlayerById(id))
			.forEach(selectedPlayers::add);
		Arrays.stream(IServerJsonOption.ELIGIBLE_PLAYER_IDS.getFrom(source, jsonObject))
			.map(id -> getGameState().getGame().getPlayerById(id))
			.forEach(eligiblePlayers::add);
		return this;
	}
}
