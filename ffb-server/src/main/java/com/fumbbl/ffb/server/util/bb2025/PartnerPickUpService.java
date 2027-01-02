package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.util.UtilPlayer;

import java.util.Arrays;

/**
 * Tells if the acting player may pick up their partner with I'll Carry You.
 */
public class PartnerPickUpService {

	public boolean canPickUp(GameState gameState) {
		Game game = gameState.getGame();
		ActingPlayer actingPlayer = game.getActingPlayer();
		return actingPlayer.getPlayer() != null && gameState.getCarriedPlayer() == null
			&& Arrays.stream(UtilPlayer.findPickUpPartners(game, actingPlayer.getPlayer()))
			.anyMatch(actingPlayer::isInitialAdjacentPartner);
	}
}
