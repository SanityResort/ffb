package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.Weather;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.property.NamedProperties;
import com.fumbbl.ffb.net.commands.ClientCommandActingPlayer;
import com.fumbbl.ffb.util.UtilCards;
import com.fumbbl.ffb.util.UtilPlayer;

/**
 * Tells if a player who already declared an action may change it, e.g. from moving to throwing the ball.
 * <p>
 * Mirrors the changes the client offers. Withdrawing an action declared after rolling for Squig Rage is not covered.
 */
public class PlayerActionChangeService {

	/**
	 * @return true if the command names the acting player and an action they may change to, including the current one as
	 * this is how jumping is toggled
	 */
	public boolean isAllowed(Game game, ClientCommandActingPlayer command) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		return actingPlayer.getPlayer() != null && actingPlayer.getPlayerId().equals(command.getPlayerId())
			&& isAllowed(game, command.getPlayerAction());
	}

	private boolean isAllowed(Game game, PlayerAction requested) {
		ActingPlayer actingPlayer = game.getActingPlayer();
		PlayerAction current = actingPlayer.getPlayerAction();
		if (current == null || requested == null) {
			return false;
		}
		if (current == requested) {
			return true;
		}
		// a player suffering from Blood Lust may give up their action to get to a team-mate
		if (actingPlayer.isSufferingBloodLust() && (requested == PlayerAction.MOVE
			|| (requested == PlayerAction.BLITZ_MOVE && current.isBlitzing()))) {
			return true;
		}
		switch (requested) {
			case MOVE:
				return current == PlayerAction.GAZE;
			case BLITZ_MOVE:
				return current == PlayerAction.BLITZ;
			case HAND_OVER:
				return current == PlayerAction.HAND_OVER_MOVE && hasBall(game);
			case HAND_OVER_MOVE:
				return current == PlayerAction.HAND_OVER;
			case PASS:
				return current == PlayerAction.HAIL_MARY_PASS || (current == PlayerAction.PASS_MOVE && hasBall(game));
			case PASS_MOVE:
				return current == PlayerAction.PASS || current == PlayerAction.HAIL_MARY_PASS;
			case HAIL_MARY_PASS:
				return (current == PlayerAction.PASS || current == PlayerAction.PASS_MOVE) && hasBall(game)
					&& canThrowHailMary(game);
			case THROW_BOMB:
				return current == PlayerAction.HAIL_MARY_BOMB;
			case HAIL_MARY_BOMB:
				return current == PlayerAction.THROW_BOMB && canThrowHailMary(game);
			case THROW_TEAM_MATE:
				return current == PlayerAction.THROW_TEAM_MATE_MOVE;
			case THROW_TEAM_MATE_MOVE:
				return current == PlayerAction.THROW_TEAM_MATE;
			case KICK_TEAM_MATE:
				return current == PlayerAction.KICK_TEAM_MATE_MOVE;
			case KICK_TEAM_MATE_MOVE:
				return current == PlayerAction.KICK_TEAM_MATE;
			case PUNT:
				return current == PlayerAction.PUNT_MOVE && hasBall(game);
			case PUNT_MOVE:
				return current == PlayerAction.PUNT;
			case PUTRID_REGURGITATION_BLITZ:
				return (current == PlayerAction.PUTRID_REGURGITATION_MOVE || current == PlayerAction.PUTRID_REGURGITATION_BLOCK)
					&& UtilCards.hasUnusedSkillWithProperty(actingPlayer, NamedProperties.canUseVomitAfterBlock);
			case PUTRID_REGURGITATION_MOVE:
				return current == PlayerAction.PUTRID_REGURGITATION_BLITZ;
			default:
				return false;
		}
	}

	private boolean hasBall(Game game) {
		return UtilPlayer.hasBall(game, game.getActingPlayer().getPlayer());
	}

	private boolean canThrowHailMary(Game game) {
		return game.getActingPlayer().getPlayer().hasSkillProperty(NamedProperties.canPassToAnySquare)
			&& game.getFieldModel().getWeather() != Weather.BLIZZARD;
	}
}
