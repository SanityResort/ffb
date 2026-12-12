package com.fumbbl.ffb.client.state.logic;

import com.fumbbl.ffb.DiceDecoration;
import com.fumbbl.ffb.FactoryType;
import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.factory.LogicPluginFactory;
import com.fumbbl.ffb.client.net.ClientCommunication;
import com.fumbbl.ffb.client.state.logic.interaction.InteractionResult;
import com.fumbbl.ffb.client.state.logic.plugin.LogicPlugin;
import com.fumbbl.ffb.client.state.logic.plugin.bb2025.BlockLogicExtensionPlugin;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.BlockKind;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.RosterPlayer;
import com.fumbbl.ffb.model.TargetSelectionState;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.skill.bb2025.MonstrousMouth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;

/**
 * A blitzing player with Monstrous Mouth next to the blitz target, using the BB2025 block plugin.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BlitzLogicModuleTest {

	private static final String ATTACKER_ID = "attacker";
	private static final String TARGET_ID = "target";
	private static final FieldCoordinate ATTACKER_COORDINATE = new FieldCoordinate(10, 7);
	private static final FieldCoordinate TARGET_COORDINATE = new FieldCoordinate(11, 7);
	private static final FieldCoordinate OTHER_OPPONENT_COORDINATE = new FieldCoordinate(10, 8);

	@Mock
	private FantasyFootballClient client;
	@Mock
	private Game game;
	@Mock
	private ClientCommunication communication;
	@Mock
	private LogicPluginFactory logicPluginFactory;
	@Mock
	private Team teamAway;

	private FieldModel fieldModel;
	private ActingPlayer actingPlayer;
	private RosterPlayer attacker;
	private RosterPlayer target;
	private BlitzLogicModule logicModule;

	@BeforeEach
	void setUp() {
		fieldModel = new FieldModel(game);
		actingPlayer = new ActingPlayer(game);
		given(client.getGame()).willReturn(game);
		given(client.getCommunication()).willReturn(communication);
		given(game.getFieldModel()).willReturn(fieldModel);
		given(game.getActingPlayer()).willReturn(actingPlayer);
		given(game.getTurnMode()).willReturn(TurnMode.REGULAR);
		given(game.getTeamAway()).willReturn(teamAway);
		doReturn(logicPluginFactory).when(game).getFactory(FactoryType.Factory.LOGIC_PLUGIN);
		given(logicPluginFactory.forType(LogicPlugin.Type.BLOCK)).willReturn(new BlockLogicExtensionPlugin());

		MonstrousMouth monstrousMouth = new MonstrousMouth();
		monstrousMouth.postConstruct();
		attacker = place(ATTACKER_ID, ATTACKER_COORDINATE, PlayerState.MOVING);
		attacker.addSkill(monstrousMouth);
		target = opponent(TARGET_ID, TARGET_COORDINATE);

		actingPlayer.setPlayerId(ATTACKER_ID);
		actingPlayer.setPlayerAction(PlayerAction.BLITZ_MOVE);
		fieldModel.setTargetSelectionState(new TargetSelectionState(TARGET_ID));
		fieldModel.add(new DiceDecoration(TARGET_COORDINATE, 1, BlockKind.BLOCK));

		logicModule = new BlitzLogicModule(client);
	}

	@Test
	void blockMenuOffersChompForBlitzTarget() {
		InteractionResult result = logicModule.playerInteraction(target);

		assertEquals(InteractionResult.Kind.SELECT_ACTION, result.getKind());
		assertTrue(result.getActionContext().getActions().contains(ClientAction.CHOMP));
	}

	@Test
	void blockMenuDoesNotOfferChompForTargetAlreadyChompedByAttacker() {
		// another adjacent opponent could still be chomped, which must not matter for the target
		opponent("otherOpponent", OTHER_OPPONENT_COORDINATE);
		fieldModel.addChomp(attacker, target);

		InteractionResult result = logicModule.playerInteraction(target);

		assertEquals(InteractionResult.Kind.SELECT_ACTION, result.getKind());
		assertTrue(result.getActionContext().getActions().contains(ClientAction.BLOCK));
		assertFalse(result.getActionContext().getActions().contains(ClientAction.CHOMP));
	}

	private RosterPlayer opponent(String id, FieldCoordinate coordinate) {
		RosterPlayer opponent = place(id, coordinate, PlayerState.STANDING);
		opponent.setTeam(teamAway);
		given(teamAway.hasPlayer(opponent)).willReturn(true);
		return opponent;
	}

	private RosterPlayer place(String id, FieldCoordinate coordinate, int base) {
		RosterPlayer player = new RosterPlayer();
		player.setId(id);
		player.setMovement(6);
		given(game.getPlayerById(id)).willAnswer(invocation -> player);
		fieldModel.setPlayerCoordinate(player, coordinate);
		fieldModel.setPlayerState(player, new PlayerState(base).changeActive(true));
		return player;
	}
}
