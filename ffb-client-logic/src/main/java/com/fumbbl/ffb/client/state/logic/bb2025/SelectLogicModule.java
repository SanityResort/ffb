package com.fumbbl.ffb.client.state.logic.bb2025;

import com.fumbbl.ffb.ClientStateId;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.net.ClientCommunication;
import com.fumbbl.ffb.client.state.logic.ClientAction;
import com.fumbbl.ffb.client.state.logic.Influences;
import com.fumbbl.ffb.client.state.logic.LogicModule;
import com.fumbbl.ffb.client.state.logic.interaction.ActionContext;
import com.fumbbl.ffb.client.state.logic.interaction.InteractionResult;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.property.ISkillProperty;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.util.UtilCards;
import com.fumbbl.ffb.util.bb2025.PlayerActionLegalityService;
import com.fumbbl.ffb.util.bb2025.SquigRageService;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * @author Kalimar
 */
public class SelectLogicModule extends LogicModule {

	/**
	 * The player action declared by each client action, in the order in which they are offered.
	 */
	private static final Map<ClientAction, PlayerAction> DECLARED_ACTIONS = new LinkedHashMap<ClientAction, PlayerAction>() {{
		put(ClientAction.BLOCK, PlayerAction.BLOCK);
		put(ClientAction.STAB, PlayerAction.STAB);
		put(ClientAction.CHAINSAW, PlayerAction.CHAINSAW);
		put(ClientAction.PROJECTILE_VOMIT, PlayerAction.PROJECTILE_VOMIT);
		put(ClientAction.BREATHE_FIRE, PlayerAction.BREATHE_FIRE);
		put(ClientAction.MULTIPLE_BLOCK, PlayerAction.MULTIPLE_BLOCK);
		put(ClientAction.BOMB, PlayerAction.THROW_BOMB);
		put(ClientAction.SHOT_TO_NOTHING_BOMB, PlayerAction.THROW_BOMB);
		put(ClientAction.GAZE, PlayerAction.GAZE_MOVE);
		put(ClientAction.MOVE, PlayerAction.MOVE);
		put(ClientAction.BLITZ, PlayerAction.BLITZ_MOVE);
		put(ClientAction.FOUL, PlayerAction.FOUL_MOVE);
		put(ClientAction.PASS, PlayerAction.PASS_MOVE);
		put(ClientAction.SHOT_TO_NOTHING, PlayerAction.PASS_MOVE);
		put(ClientAction.PUNT, PlayerAction.PUNT_MOVE);
		put(ClientAction.HAND_OVER, PlayerAction.HAND_OVER_MOVE);
		put(ClientAction.THROW_TEAM_MATE, PlayerAction.THROW_TEAM_MATE_MOVE);
		put(ClientAction.KICK_TEAM_MATE, PlayerAction.KICK_TEAM_MATE_MOVE);
		put(ClientAction.BEER_BARREL_BASH, PlayerAction.THROW_KEG);
		put(ClientAction.ALL_YOU_CAN_EAT, PlayerAction.ALL_YOU_CAN_EAT);
		put(ClientAction.KICK_EM_BLOCK, PlayerAction.KICK_EM_BLOCK);
		put(ClientAction.KICK_EM_BLITZ, PlayerAction.KICK_EM_BLITZ);
		put(ClientAction.THE_FLASHING_BLADE, PlayerAction.THE_FLASHING_BLADE);
		put(ClientAction.VICIOUS_VINES, PlayerAction.VICIOUS_VINES);
		put(ClientAction.FURIOUS_OUTBURST, PlayerAction.FURIOUS_OUTPBURST);
		put(ClientAction.RECOVER, PlayerAction.REMOVE_CONFUSION);
		put(ClientAction.STAND_UP_BLITZ, PlayerAction.STAND_UP_BLITZ);
		put(ClientAction.STAND_UP, PlayerAction.STAND_UP);
		put(ClientAction.SECURE_THE_BALL, PlayerAction.SECURE_THE_BALL);
		put(ClientAction.FORGO, PlayerAction.FORGO);
		put(ClientAction.THEN_I_STARTED_BLASTIN, PlayerAction.THEN_I_STARTED_BLASTIN);
		put(ClientAction.CHOMP, PlayerAction.CHOMP);
	}};

	private final PlayerActionLegalityService playerActionLegalityService = new PlayerActionLegalityService();
	private final SquigRageService squigRageService = new SquigRageService();

	public SelectLogicModule(FantasyFootballClient pClient) {
		super(pClient);
	}

	@Override
	public void setUp() {
		super.setUp();
		client.getGame().setDefenderId(null);
		client.getClientData().clearBlockDiceResult();
	}

	public ClientStateId getId() {
		return ClientStateId.SELECT_PLAYER;
	}

	@Override
	public InteractionResult playerInteraction(Player<?> player) {
		Game game = client.getGame();
		PlayerState playerState = game.getFieldModel().getPlayerState(player);
		if (game.getTeamHome().hasPlayer(player) && playerState.isActive()
			&& !squigRageService.isActivationBlocked(game.getActingPlayer(), player)) {
			return InteractionResult.selectAction(actionContext(player));
		}
		return InteractionResult.ignore();
	}

	@Override
	public Set<ClientAction> availableActions() {
		Set<ClientAction> actions = new HashSet<>(DECLARED_ACTIONS.keySet());
		actions.add(ClientAction.SQUIG_RAGE);
		actions.add(ClientAction.END_MOVE);
		return actions;
	}

	@Override
	protected ActionContext actionContext(ActingPlayer actingPlayer) {
		throw new UnsupportedOperationException("actionContext for acting player is not supported in select context");
	}

	@Override
	protected void performAvailableAction(Player<?> player, ClientAction action) {
		if (player != null && !squigRageService.isActivationBlocked(client.getGame().getActingPlayer(), player)) {
			ClientCommunication communication = client.getCommunication();
			switch (action) {
				case END_MOVE:
					if (squigRageService.isAwaitingActionDeclaration(client.getGame().getActingPlayer())) {
						communication.sendActingPlayer(null, null, false);
					}
					break;
				case SQUIG_RAGE:
					if (squigRageService.requiresRoll(client.getGame(), player)) {
						communication.sendActingPlayer(player, PlayerAction.SQUIG_RAGE, false);
					}
					break;
				default:
					declareAction(player, action);
					break;
			}
		}
	}

	private void declareAction(Player<?> player, ClientAction action) {
		if (!isDeclarable(player, action)) {
			return;
		}
		client.getCommunication().sendActingPlayer(player, DECLARED_ACTIONS.get(action), false);
		switch (action) {
			case SHOT_TO_NOTHING:
			case SHOT_TO_NOTHING_BOMB:
				useSkill(player, NamedProperties.canGainHailMary);
				useTreacherous(player);
				break;
			case PASS:
			case HAND_OVER:
			case PUNT:
				useTreacherous(player);
				break;
			case THEN_I_STARTED_BLASTIN:
				useSkill(player, NamedProperties.canBlastRemotePlayer);
				break;
			default:
				break;
		}
	}

	private void useTreacherous(Player<?> player) {
		if (isTreacherousAvailable(player)) {
			useSkill(player, NamedProperties.canStabTeamMateForBall);
		}
	}

	private void useSkill(Player<?> player, ISkillProperty property) {
		client.getCommunication().sendUseSkill(player.getSkillWithProperty(property), true, player.getId());
	}

	private boolean isDeclarable(Player<?> player, ClientAction action) {
		if ((action == ClientAction.SHOT_TO_NOTHING || action == ClientAction.SHOT_TO_NOTHING_BOMB)
			&& !UtilCards.hasUnusedSkillWithProperty(player, NamedProperties.canGainHailMary)) {
			return false;
		}
		return playerActionLegalityService.isLegal(client.getGame(), player, DECLARED_ACTIONS.get(action));
	}

	protected ActionContext actionContext(Player<?> player) {
		ActionContext context = new ActionContext();
		Game game = client.getGame();
		// Squig Rage has to be rolled for before any action can be declared
		if (squigRageService.requiresRoll(game, player)) {
			context.add(ClientAction.SQUIG_RAGE);
			return context;
		}
		if (isTreacherousAvailable(player)) {
			context.add(Influences.BALL_ACTIONS_DUE_TO_TREACHEROUS);
		}
		DECLARED_ACTIONS.keySet().stream().filter(action -> isDeclarable(player, action)).forEach(context::add);
		if (context.getActions().contains(ClientAction.PROJECTILE_VOMIT)
			&& player.hasUnusedSkillProperty(NamedProperties.canUseVomitAfterBlock)) {
			context.add(Influences.VOMIT_DUE_TO_PUTRID_REGURGITATION);
		}
		// a player who rolled for Squig Rage may end the activation without declaring an action
		if (squigRageService.isAwaitingActionDeclaration(game.getActingPlayer())) {
			context.add(ClientAction.END_MOVE);
		}
		return context;
	}

	/**
	 * The own acting player who passed the Squig Rage roll and still has to declare an action, null if there is none.
	 */
	public Player<?> playerAwaitingActionDeclaration() {
		Game game = client.getGame();
		ActingPlayer actingPlayer = game.getActingPlayer();
		if (game.isHomePlaying() && squigRageService.isAwaitingActionDeclaration(actingPlayer)) {
			return actingPlayer.getPlayer();
		}
		return null;
	}

	@Override
	public void endTurn() {
		client.getCommunication().sendEndTurn(client.getGame().getTurnMode());
		client.getClientData().setEndTurnButtonHidden(true);
	}
}
