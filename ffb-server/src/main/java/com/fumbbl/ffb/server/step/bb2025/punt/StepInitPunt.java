package com.fumbbl.ffb.server.step.bb2025.punt;

import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.FieldCoordinateBounds;
import com.fumbbl.ffb.MoveSquare;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.RulesCollection;
import com.fumbbl.ffb.dialog.DialogPuntToCrowdParameter;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.json.UtilJson;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.net.commands.ClientCommandActingPlayer;
import com.fumbbl.ffb.net.commands.ClientCommandFieldCoordinate;
import com.fumbbl.ffb.net.commands.ClientCommandPuntToCrowd;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.IServerJsonOption;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.step.AbstractStep;
import com.fumbbl.ffb.server.step.EndTurnCommandValidator;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.step.StepCommandStatus;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.server.step.StepParameterSet;
import com.fumbbl.ffb.server.step.UtilServerSteps;
import com.fumbbl.ffb.server.step.bb2025.shared.DeclaredActionChange;
import com.fumbbl.ffb.server.util.RejectedCommandLogger;
import com.fumbbl.ffb.server.util.UtilServerDialog;
import com.fumbbl.ffb.server.util.bb2025.PlayerActionChangeService;
import com.fumbbl.ffb.util.StringTool;
import com.fumbbl.ffb.util.UtilCards;
import com.fumbbl.ffb.util.UtilPlayer;
import com.fumbbl.ffb.util.bb2025.TurnActionLimitService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RulesCollection(RulesCollection.Rules.BB2025)
public class StepInitPunt extends AbstractStep {

	private boolean endPlayerAction, endTurn;
	private String goToLabelOnEnd;
	private FieldCoordinate coordinateTo;
	private Boolean puntToCrowd;
	private final TurnActionLimitService turnActionLimitService = new TurnActionLimitService();
	private final PlayerActionChangeService playerActionChangeService = new PlayerActionChangeService();
	private final DeclaredActionChange declaredActionChange = new DeclaredActionChange();

	public StepInitPunt(GameState pGameState) {
		super(pGameState);
	}

	@Override
	public StepId getId() {
		return StepId.INIT_PUNT;
	}

	@Override
	public void init(StepParameterSet pParameterSet) {
		super.init(pParameterSet);
		if (pParameterSet != null) {
			Arrays.stream(pParameterSet.values()).forEach(parameter -> {
				if (parameter.getKey() == StepParameterKey.GOTO_LABEL_ON_END) {
					goToLabelOnEnd = (String) parameter.getValue();
				}
			});
		}
	}

	@Override
	public StepCommandStatus handleCommand(ReceivedCommand pReceivedCommand) {
		StepCommandStatus commandStatus = super.handleCommand(pReceivedCommand);
		if (commandStatus == StepCommandStatus.UNHANDLED_COMMAND
			&& UtilServerSteps.checkCommandIsFromCurrentPlayer(getGameState(), pReceivedCommand)) {
			switch (pReceivedCommand.getId()) {
				case CLIENT_END_TURN:
					if (new EndTurnCommandValidator().isValid(getGameState(), pReceivedCommand)) {
						endTurn = true;
						commandStatus = StepCommandStatus.EXECUTE_STEP;
					}
					break;
				case CLIENT_ACTING_PLAYER:
					ClientCommandActingPlayer actingPlayerCommand = (ClientCommandActingPlayer) pReceivedCommand.getCommand();
					// after rolling for Squig Rage the punt may be changed into a different action before choosing a direction
					if (declaredActionChange.isRequested(getGameState().getGame(), actingPlayerCommand)) {
						declaredActionChange.returnToActionSelection(this);
						commandStatus = StepCommandStatus.SKIP_STEP;
						break;
					}
					if (StringTool.isProvided(actingPlayerCommand.getPlayerId())) {
						Game game = getGameState().getGame();
						if (!playerActionChangeService.isAllowed(game, actingPlayerCommand)
							|| !turnActionLimitService.isActionAvailable(game, game.getPlayerById(actingPlayerCommand.getPlayerId()),
							actingPlayerCommand.getPlayerAction())) {
							reject(pReceivedCommand, "action can not be changed to " + actingPlayerCommand.getPlayerAction());
							break;
						}
						UtilServerSteps.changePlayerAction(this, actingPlayerCommand.getPlayerId(),
							actingPlayerCommand.getPlayerAction(), actingPlayerCommand.isJumping());
					} else {
						endPlayerAction = true;
					}
					commandStatus = StepCommandStatus.EXECUTE_STEP;
					break;
				case CLIENT_FIELD_COORDINATE:
					ClientCommandFieldCoordinate commandFieldCoordinate =
						(ClientCommandFieldCoordinate) pReceivedCommand.getCommand();
					FieldCoordinate requestedCoordinate = commandFieldCoordinate.getFieldCoordinate();
					if (requestedCoordinate != null
						&& !UtilServerSteps.checkCommandIsFromHomePlayer(getGameState(), pReceivedCommand)) {
						requestedCoordinate = requestedCoordinate.transform();
					}
					if (isAskingForCrowd() || !isPuntSquare(requestedCoordinate)) {
						reject(pReceivedCommand, "illegal punt square");
						break;
					}
					coordinateTo = requestedCoordinate;
					commandStatus = StepCommandStatus.EXECUTE_STEP;
					break;
				case CLIENT_PUNT_TO_CROWD:
					if (!isAskingForCrowd()) {
						reject(pReceivedCommand, "punting to the crowd has not been offered");
						break;
					}
					ClientCommandPuntToCrowd clientCommandPuntToCrowd = (ClientCommandPuntToCrowd) pReceivedCommand.getCommand();
					puntToCrowd = clientCommandPuntToCrowd.isPuntToCrowd();
					commandStatus = StepCommandStatus.EXECUTE_STEP;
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


	private boolean isAskingForCrowd() {
		return getGameState().getGame().getDialogParameter() instanceof DialogPuntToCrowdParameter;
	}

	private boolean isPuntSquare(FieldCoordinate coordinate) {
		Game game = getGameState().getGame();
		Player<?> punter = game.getActingPlayer().getPlayer();
		return punter != null && coordinate != null && UtilPlayer.hasBall(game, punter)
			&& findPuntSquares(game.getFieldModel().getPlayerCoordinate(punter)).contains(coordinate);
	}

	private void reject(ReceivedCommand receivedCommand, String reason) {
		new RejectedCommandLogger().log(this, receivedCommand, reason);
	}

	@Override
	public void start() {
		super.start();
		executeStep();
	}

	private void executeStep() {

		Game game = getGameState().getGame();
		FieldModel fieldModel = game.getFieldModel();
		ActingPlayer actingPlayer = game.getActingPlayer();
		FieldCoordinate playerCoordinate = fieldModel.getPlayerCoordinate(actingPlayer.getPlayer());

		Skill skill = UtilCards.getUnusedSkillWithProperty(actingPlayer, NamedProperties.canPunt);
		if (endTurn) {
			publishParameter(new StepParameter(StepParameterKey.END_TURN, true));
			publishParameter(StepParameter.from(StepParameterKey.CHECK_FORGO, true));
			getResult().setNextAction(StepAction.GOTO_LABEL, goToLabelOnEnd);
		} else if (endPlayerAction) {
			publishParameter(new StepParameter(StepParameterKey.END_PLAYER_ACTION, true));
			getResult().setNextAction(StepAction.GOTO_LABEL, goToLabelOnEnd);
		} else if (actingPlayer.getPlayerAction() == PlayerAction.PUNT && skill != null
			&& UtilPlayer.hasBall(game, actingPlayer.getPlayer())) {
			if (puntToCrowd == null
				&& !FieldCoordinateBounds.SIDELINE_LOWER.isInBounds(playerCoordinate)
				&& !FieldCoordinateBounds.SIDELINE_UPPER.isInBounds(playerCoordinate)
				&& !FieldCoordinateBounds.ENDZONE_AWAY.isInBounds(playerCoordinate)
				&& !FieldCoordinateBounds.ENDZONE_HOME.isInBounds(playerCoordinate)) {
				puntToCrowd = false;
			}
			if (puntToCrowd == null) {
				UtilServerDialog.showDialog(getGameState(), new DialogPuntToCrowdParameter(), false);
				getResult().setNextAction(StepAction.CONTINUE);
			} else if (puntToCrowd) {
				publishParameter(new StepParameter(StepParameterKey.TOUCHBACK, true));
				getResult().setNextAction(StepAction.NEXT_STEP);
			} else if (coordinateTo != null) {
				publishParameter(new StepParameter(StepParameterKey.COORDINATE_TO, coordinateTo));
				publishParameter(new StepParameter(StepParameterKey.COORDINATE_FROM, playerCoordinate));
				fieldModel.clearMoveSquares();
				getResult().setNextAction(StepAction.NEXT_STEP);
			} else {
				findPuntSquares(playerCoordinate).stream()
					.map(coord -> new MoveSquare(coord, 0, 0))
					.forEach(fieldModel::add);
				getResult().setNextAction(StepAction.CONTINUE);
			}
		} else {
			getResult().setNextAction(StepAction.GOTO_LABEL, goToLabelOnEnd);
		}
	}

	private Set<FieldCoordinate> findPuntSquares(FieldCoordinate playerCoordinate) {
		List<Integer> deltas = new ArrayList<Integer>() {{
			add(1);
			add(-1);
		}};

		Set<FieldCoordinate> coordinates = new HashSet<>();

		for (int delta : deltas) {
			FieldCoordinate deltaX = playerCoordinate.add(delta, 0);
			if (FieldCoordinateBounds.FIELD.isInBounds(deltaX)) {
				coordinates.add(deltaX);
			}
			FieldCoordinate deltaY = playerCoordinate.add(0, delta);
			if (FieldCoordinateBounds.FIELD.isInBounds(deltaY)) {
				coordinates.add(deltaY);
			}
		}
		return coordinates;
	}

	@Override
	public JsonObject toJsonValue() {
		JsonObject jsonObject = super.toJsonValue();
		IServerJsonOption.END_TURN.addTo(jsonObject, endTurn);
		IServerJsonOption.END_PLAYER_ACTION.addTo(jsonObject, endPlayerAction);
		IServerJsonOption.GOTO_LABEL_ON_END.addTo(jsonObject, goToLabelOnEnd);
		IServerJsonOption.COORDINATE_TO.addTo(jsonObject, coordinateTo);
		return jsonObject;
	}

	@Override
	public AbstractStep initFrom(IFactorySource source, JsonValue jsonValue) {
		super.initFrom(source, jsonValue);
		JsonObject jsonObject = UtilJson.toJsonObject(jsonValue);
		endPlayerAction = IServerJsonOption.END_PLAYER_ACTION.getFrom(source, jsonObject);
		endTurn = IServerJsonOption.END_TURN.getFrom(source, jsonObject);
		goToLabelOnEnd = IServerJsonOption.GOTO_LABEL_ON_END.getFrom(source, jsonObject);
		coordinateTo = IServerJsonOption.COORDINATE_TO.getFrom(source, jsonObject);
		return this;
	}
}
