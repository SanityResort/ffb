package com.fumbbl.ffb.client.state.logic.bb2025;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.net.ClientCommunication;
import com.fumbbl.ffb.client.state.logic.ClientAction;
import com.fumbbl.ffb.client.state.logic.Influences;
import com.fumbbl.ffb.client.state.logic.interaction.ActionContext;
import com.fumbbl.ffb.client.state.logic.interaction.InteractionResult;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.FieldModel;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.RosterPlayer;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.model.skill.Skill;
import com.fumbbl.ffb.skill.bb2025.special.PutridRegurgitation;
import com.fumbbl.ffb.skill.mixed.special.ShotToNothing;
import com.fumbbl.ffb.util.bb2025.PlayerActionLegalityService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * The rules for the actions themselves are covered by the tests of {@link PlayerActionLegalityService}.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SelectLogicModuleTest {

	@Mock
	private FantasyFootballClient client;
	@Mock
	private Game game;
	@Mock
	private ClientCommunication communication;
	@Mock
	private Team team;

	private final Set<PlayerAction> legalActions = EnumSet.noneOf(PlayerAction.class);
	private MockedConstruction<PlayerActionLegalityService> legalityServices;
	private RosterPlayer player;
	private SelectLogicModule logicModule;

	@BeforeEach
	void setUp() {
		FieldModel fieldModel = new FieldModel(game);
		given(client.getGame()).willReturn(game);
		given(client.getCommunication()).willReturn(communication);
		given(game.getFieldModel()).willReturn(fieldModel);
		given(game.getActingPlayer()).willReturn(new ActingPlayer(game));
		given(game.getTurnMode()).willReturn(TurnMode.REGULAR);
		given(game.getTeamHome()).willReturn(team);
		given(team.hasPlayer(any())).willReturn(true);

		player = new RosterPlayer();
		player.setId("player");
		player.setTeam(team);
		fieldModel.setPlayerCoordinate(player, new FieldCoordinate(10, 7));
		fieldModel.setPlayerState(player, new PlayerState(PlayerState.STANDING).changeActive(true));

		legalityServices = mockConstruction(PlayerActionLegalityService.class, (service, context) ->
			given(service.isLegal(same(game), same(player), any()))
				.willAnswer(invocation -> legalActions.contains(invocation.<PlayerAction>getArgument(2))));
		logicModule = new SelectLogicModule(client);
	}

	@AfterEach
	void tearDown() {
		legalityServices.close();
	}

	@Test
	void menuOffersExactlyTheLegalActions() {
		assertEquals(Collections.emptyList(), menu().getActions());

		legal(PlayerAction.FORGO, PlayerAction.MOVE, PlayerAction.BLITZ_MOVE, PlayerAction.BLOCK, PlayerAction.PASS_MOVE,
			PlayerAction.THROW_BOMB);

		assertEquals(Arrays.asList(ClientAction.BLOCK, ClientAction.BOMB, ClientAction.MOVE, ClientAction.BLITZ,
			ClientAction.PASS, ClientAction.FORGO), menu().getActions());
	}

	@Test
	void shotToNothingIsOfferedWithTheSkillOnly() {
		add(new ShotToNothing());
		assertEquals(Collections.emptyList(), menu().getActions());

		legal(PlayerAction.PASS_MOVE, PlayerAction.THROW_BOMB);

		assertEquals(Arrays.asList(ClientAction.BOMB, ClientAction.SHOT_TO_NOTHING_BOMB, ClientAction.PASS,
			ClientAction.SHOT_TO_NOTHING), menu().getActions());
	}

	@Test
	void vomitIsLabelledAsPutridRegurgitation() {
		legal(PlayerAction.PROJECTILE_VOMIT);
		assertEquals(Collections.emptyList(), menu().getInfluences());

		add(new PutridRegurgitation());

		assertEquals(Collections.singletonList(Influences.VOMIT_DUE_TO_PUTRID_REGURGITATION), menu().getInfluences());
	}

	@Test
	void everyOfferedActionIsDeclared() {
		add(new ShotToNothing());
		legal(PlayerAction.values());
		List<ClientAction> actions = menu().getActions();

		// Squig Rage and the end of the activation are only offered to players who have that skill
		assertEquals(logicModule.availableActions().size() - 2, actions.size());
		assertTrue(logicModule.availableActions().containsAll(actions));
	}

	@Test
	void legalActionIsSentWithTheUsedSkill() {
		Skill shotToNothing = add(new ShotToNothing());
		legal(PlayerAction.PASS_MOVE);

		logicModule.perform(player, ClientAction.SHOT_TO_NOTHING);

		InOrder order = inOrder(communication);
		order.verify(communication).sendActingPlayer(player, PlayerAction.PASS_MOVE, false);
		order.verify(communication).sendUseSkill(shotToNothing, true, "player");
		verifyNoMoreInteractions(communication);
	}

	@Test
	void hotkeyOfAnIllegalActionSendsNothing() {
		legal(PlayerAction.MOVE);

		for (ClientAction action : logicModule.availableActions()) {
			if (action != ClientAction.MOVE) {
				logicModule.perform(player, action);
			}
		}
		verifyNoInteractions(communication);

		logicModule.perform(player, ClientAction.MOVE);
		verify(communication).sendActingPlayer(player, PlayerAction.MOVE, false);
	}

	private ActionContext menu() {
		InteractionResult result = logicModule.playerInteraction(player);
		assertEquals(InteractionResult.Kind.SELECT_ACTION, result.getKind());
		return result.getActionContext();
	}

	private void legal(PlayerAction... actions) {
		legalActions.addAll(Arrays.asList(actions));
	}

	private Skill add(Skill skill) {
		skill.postConstruct();
		player.addSkill(skill);
		return skill;
	}
}
