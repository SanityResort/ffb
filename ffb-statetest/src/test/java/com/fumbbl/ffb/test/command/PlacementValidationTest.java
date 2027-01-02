package com.fumbbl.ffb.test.command;

import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerChoiceMode;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogPlayerChoiceParameter;
import com.fumbbl.ffb.dialog.DialogUseInducementParameter;
import com.fumbbl.ffb.factory.InducementTypeFactory;
import com.fumbbl.ffb.inducement.Inducement;
import com.fumbbl.ffb.inducement.InducementType;
import com.fumbbl.ffb.inducement.Usage;
import com.fumbbl.ffb.model.SpecialRule;
import com.fumbbl.ffb.net.commands.ClientCommandUseInducement;
import com.fumbbl.ffb.server.step.StepId;
import com.fumbbl.ffb.server.step.StepParameter;
import com.fumbbl.ffb.server.step.StepParameterKey;
import com.fumbbl.ffb.test.Commands;
import com.fumbbl.ffb.test.TestRolls;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Players placed after the regular setup, by swarming or Dwarfen Wisdom.
 */
class PlacementValidationTest extends KickoffCommandTestBase {

	@Test
	void swarmingPlacesLinemenFromTheReserves() {
		startSwarming();

		send(place("home" + RESERVE_LINEMAN, 5, 5), homeCoach);
		assertEquals(new FieldCoordinate(5, 5), square("home" + RESERVE_LINEMAN));
		send(place("home" + RESERVE_LINEMAN, 6, 6), homeCoach);
		assertEquals(new FieldCoordinate(6, 6), square("home" + RESERVE_LINEMAN));

		send(endTurn(clientCoordinates(true)), homeCoach);
		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
	}

	@Test
	void swarmingDoesNotAllowOtherPlacements() {
		startSwarming();

		assertIgnored(place("home" + RESERVE_LINEMAN, 5, 5), awayCoach);
		assertIgnored(place("away" + RESERVE_LINEMAN, 5, 5), awayCoach);
		assertIgnored(place("home" + RESERVE_LINEMAN, 15, 5), homeCoach);
		assertIgnored(place("home" + RESERVE_BLITZER, 5, 5), homeCoach);
		assertIgnored(place("home" + PLAYER, 5, 5), homeCoach);
		assertIgnored(place("home" + KNOCKED_OUT, 5, 5), homeCoach);
	}

	@Test
	void swarmingEndTurnMovesOnlySwarmingPlayers() {
		startSwarming();
		Map<String, FieldCoordinate> coordinates = clientCoordinates(true);
		coordinates.put("home" + PLAYER, new FieldCoordinate(5, 1));
		coordinates.put("home" + RESERVE_LINEMAN, new FieldCoordinate(5, 5));

		send(endTurn(coordinates), homeCoach);

		assertEquals(new FieldCoordinate(3, 1), square("home" + PLAYER));
		assertEquals(new FieldCoordinate(5, 5), square("home" + RESERVE_LINEMAN));
	}

	@Test
	void linemenWhoWereAlreadyOnThePitchDoNotSwarm() {
		game.getFieldModel().setPlayerState(player("home" + KNOCKED_OUT),
			new PlayerState(PlayerState.STANDING).changeActive(true));
		game.getFieldModel().setPlayerCoordinate(player("home" + KNOCKED_OUT), new FieldCoordinate(8, 8));
		startSwarming();

		assertIgnored(place("home" + KNOCKED_OUT, 9, 9), homeCoach);
	}

	@Test
	void dwarfenWisdomMovesOnlyTheSelectedPlayers() {
		startDwarfenWisdom();
		assertIgnored(place("home" + PLAYER, 5, 1), homeCoach);

		TestRolls.on(state).general(2);
		send(new ClientCommandUseInducement(dwarfenWisdom()), homeCoach);
		assertEquals(2, ((DialogPlayerChoiceParameter) game.getDialogParameter()).getMaxSelects());
		assertIgnored(new ClientCommandUseInducement(dwarfenWisdom()), homeCoach);
		assertIgnored(new ClientCommandUseInducement((InducementType) null), homeCoach);
		assertIgnored(place("home" + PLAYER, 5, 1), homeCoach);

		assertIgnored(Commands.playerChoice(PlayerChoiceMode.DWARFEN_WISDOM), homeCoach);
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.DWARFEN_WISDOM, player("home" + PLAYER)), awayCoach);
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.DWARFEN_WISDOM, player("home" + RESERVE_LINEMAN)), homeCoach);
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.DWARFEN_WISDOM, player("home3"), player("home4"),
			player("home5")), homeCoach);

		send(Commands.playerChoice(PlayerChoiceMode.DWARFEN_WISDOM, player("home" + PLAYER)), homeCoach);
		assertEquals(TurnMode.DWARFEN_WISDOM, game.getTurnMode());
		assertEquals(0, uses());
		assertIgnored(Commands.playerChoice(PlayerChoiceMode.DWARFEN_WISDOM, player("home" + OTHER_PLAYER)), homeCoach);
		assertIgnored(place("home" + OTHER_PLAYER, 5, 1), homeCoach);
		assertIgnored(place("home" + PLAYER, 5, 1), awayCoach);

		send(place("home" + PLAYER, 5, 1), homeCoach);
		assertEquals(new FieldCoordinate(5, 1), square("home" + PLAYER));
		send(endTurn(clientCoordinates(true)), homeCoach);
		assertEquals(TurnMode.KICKOFF, game.getTurnMode());
		assertNotEquals(StepId.DWARFEN_WISDOM, state.getCurrentStep().getId());
	}

	@Test
	void dwarfenWisdomAcceptsOnlyTheOfferedInducement() {
		startDwarfenWisdom();
		InducementType otherType = game.<InducementTypeFactory>getFactory(FactoryType.Factory.INDUCEMENT_TYPE).allTypes()
			.stream().filter(type -> type.hasUsage(Usage.AVOID_BAN)).findFirst().orElseThrow(IllegalStateException::new);

		assertIgnored(new ClientCommandUseInducement(otherType), homeCoach);
		assertIgnored(new ClientCommandUseInducement(dwarfenWisdom()), awayCoach);
		assertIgnored(new ClientCommandUseInducement((InducementType) null), awayCoach);
	}

	@Test
	void dwarfenWisdomCanBeDeclined() {
		startDwarfenWisdom();

		send(new ClientCommandUseInducement((InducementType) null), homeCoach);

		assertNotEquals(StepId.DWARFEN_WISDOM, state.getCurrentStep().getId());
		assertEquals(1, uses());
	}

	private void startSwarming() {
		game.getTeamHome().getSpecialRules().add(SpecialRule.SWARMING);
		TestRolls.on(state).general(2);
		start(StepId.SWARMING, StepParameter.from(StepParameterKey.HANDLE_RECEIVING_TEAM, false));
		assertEquals(TurnMode.SWARMING, game.getTurnMode());
		assertFalse(playerState("home" + PLAYER).isActive());
	}

	private void startDwarfenWisdom() {
		game.getTurnDataHome().getInducementSet().addInducement(new Inducement(dwarfenWisdom(), 1));
		start(StepId.DWARFEN_WISDOM, StepParameter.from(StepParameterKey.HANDLE_RECEIVING_TEAM, false));
		assertTrue(game.getDialogParameter() instanceof DialogUseInducementParameter);
	}

	private int uses() {
		Inducement inducement = game.getTurnDataHome().getInducementSet().get(dwarfenWisdom());
		return inducement.getValue() - inducement.getUses();
	}

	private InducementType dwarfenWisdom() {
		return game.<InducementTypeFactory>getFactory(FactoryType.Factory.INDUCEMENT_TYPE).allTypes().stream()
			.filter(type -> type.hasUsage(Usage.RESETUP_D3_PLAYERS)).findFirst().orElseThrow(IllegalStateException::new);
	}
}
