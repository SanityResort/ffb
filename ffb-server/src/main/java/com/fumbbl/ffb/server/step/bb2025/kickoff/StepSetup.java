package com.fumbbl.ffb.server.step.bb2025.kickoff;

import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.RulesCollection;
import com.fumbbl.ffb.SoundId;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.factory.MechanicsFactory;
import com.fumbbl.ffb.inducement.InducementPhase;
import com.fumbbl.ffb.json.UtilJson;
import com.fumbbl.ffb.mechanics.Mechanic;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.net.commands.ClientCommandTeamSetupDelete;
import com.fumbbl.ffb.net.commands.ClientCommandTeamSetupLoad;
import com.fumbbl.ffb.net.commands.ClientCommandTeamSetupSave;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.IServerJsonOption;
import com.fumbbl.ffb.server.factory.SequenceGeneratorFactory;
import com.fumbbl.ffb.server.mechanic.SetupMechanic;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.step.StepCommandStatus;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.UtilServerSteps;
import com.fumbbl.ffb.server.step.generator.SequenceGenerator;
import com.fumbbl.ffb.server.step.generator.common.Inducement;
import com.fumbbl.ffb.server.util.UtilServerSetup;
import com.fumbbl.ffb.util.StringTool;
import com.fumbbl.ffb.util.UtilBox;

@RulesCollection(RulesCollection.Rules.BB2025)
public final class StepSetup extends AbstractSetupStep {

	private boolean fEndSetup;

	public StepSetup(GameState pGameState) {
		super(pGameState);
	}

	public StepId getId() {
		return StepId.SETUP;
	}

	@Override
	public void start() {
		executeStep();
	}

	@Override
	public StepCommandStatus handleCommand(ReceivedCommand pReceivedCommand) {
		StepCommandStatus commandStatus = super.handleCommand(pReceivedCommand);
		if (commandStatus == StepCommandStatus.UNHANDLED_COMMAND) {
			switch (pReceivedCommand.getId()) {
				case CLIENT_TEAM_SETUP_LOAD:
				case CLIENT_TEAM_SETUP_SAVE:
				case CLIENT_TEAM_SETUP_DELETE:
					commandStatus = handleSavedSetups(pReceivedCommand);
					break;
				case CLIENT_SETUP_PLAYER:
					commandStatus = setupPlayer(pReceivedCommand, player -> true);
					break;
				case CLIENT_END_TURN:
					if (endTurnCommandValidator.isValid(getGameState(), pReceivedCommand, TurnMode.SETUP)) {
						applyPlayerCoordinates(pReceivedCommand, player -> true);
						fEndSetup = true;
						commandStatus = StepCommandStatus.EXECUTE_STEP;
					}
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

	private StepCommandStatus handleSavedSetups(ReceivedCommand receivedCommand) {
		if (!UtilServerSteps.checkCommandIsFromCurrentPlayer(getGameState(), receivedCommand)) {
			reject(receivedCommand, "not sent by the active coach");
			return StepCommandStatus.UNHANDLED_COMMAND;
		}
		switch (receivedCommand.getId()) {
			case CLIENT_TEAM_SETUP_LOAD:
				String setupName = ((ClientCommandTeamSetupLoad) receivedCommand.getCommand()).getSetupName();
				if (StringTool.isProvided(setupName)) {
					setupCommandService.loadTeamSetup(getGameState(), setupName);
				} else {
					// without a name the client asks for the list of all setups
					UtilServerSetup.loadTeamSetup(getGameState(), null);
				}
				break;
			case CLIENT_TEAM_SETUP_SAVE:
				ClientCommandTeamSetupSave saveSetupCommand = (ClientCommandTeamSetupSave) receivedCommand.getCommand();
				if (saveSetupCommand.getPlayerNumbers().length != saveSetupCommand.getPlayerCoordinates().length) {
					reject(receivedCommand, "number of players and coordinates is different");
					return StepCommandStatus.UNHANDLED_COMMAND;
				}
				UtilServerSetup.saveTeamSetup(getGameState(), saveSetupCommand.getSetupName(),
					saveSetupCommand.getPlayerNumbers(), saveSetupCommand.getPlayerCoordinates());
				break;
			default:
				ClientCommandTeamSetupDelete deleteSetupCommand = (ClientCommandTeamSetupDelete) receivedCommand.getCommand();
				UtilServerSetup.deleteTeamSetup(getGameState(), deleteSetupCommand.getSetupName());
				break;
		}
		return StepCommandStatus.SKIP_STEP;
	}

	private void executeStep() {
		Game game = getGameState().getGame();
		if (fEndSetup) {
			getResult().setSound(SoundId.DING);
			MechanicsFactory mechanicsFactory = game.getFactory(FactoryType.Factory.MECHANIC);
			SetupMechanic mechanic = (SetupMechanic) mechanicsFactory.forName(Mechanic.Type.SETUP.name());
			if (mechanic.checkSetup(getGameState(), game.isHomePlaying())) {
				game.setHomePlaying(!game.isHomePlaying());
				game.getTurnData().setTurnStarted(false);
				game.getTurnData().setFirstTurnAfterKickoff(false);
				UtilBox.refreshBoxes(game);
				if (!game.isSetupOffense()) {
					game.setSetupOffense(true);
					SequenceGeneratorFactory factory = game.getFactory(FactoryType.Factory.SEQUENCE_GENERATOR);
					((Inducement) factory.forName(SequenceGenerator.Type.Inducement.name()))
						.pushSequence(new Inducement.SequenceParams(getGameState(), InducementPhase.BEFORE_SETUP, game.isHomePlaying()));
					((Inducement) factory.forName(SequenceGenerator.Type.Inducement.name()))
						.pushSequence(new Inducement.SequenceParams(getGameState(), InducementPhase.BEFORE_SETUP, !game.isHomePlaying()));
				}
				getResult().setNextAction(StepAction.NEXT_STEP);
			} else {
				fEndSetup = false;
			}
		}
	}

	// JSON serialization

	@Override
	public JsonObject toJsonValue() {
		JsonObject jsonObject = super.toJsonValue();
		IServerJsonOption.END_KICKOFF.addTo(jsonObject, fEndSetup);
		return jsonObject;
	}

	@Override
	public StepSetup initFrom(IFactorySource source, JsonValue jsonValue) {
		super.initFrom(source, jsonValue);
		JsonObject jsonObject = UtilJson.toJsonObject(jsonValue);
		fEndSetup = IServerJsonOption.END_KICKOFF.getFrom(source, jsonObject);
		return this;
	}

}
