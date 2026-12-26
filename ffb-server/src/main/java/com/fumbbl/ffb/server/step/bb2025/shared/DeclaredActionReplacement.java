package com.fumbbl.ffb.server.step.bb2025.shared;

import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.mechanics.GameMechanic;
import com.fumbbl.ffb.mechanics.Mechanic;
import com.fumbbl.ffb.model.ActingPlayer;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.report.ReportPlayerAction;
import com.fumbbl.ffb.server.step.IStep;

/**
 * Handles an acting player declaring a different action without being deselected in between, e.g. after a failed
 * Bloodlust roll or with a third party client.
 */
public class DeclaredActionReplacement {

	/**
	 * Removes the block dice shown for the previous action and logs the new one. Has to be called before the action is
	 * changed and does nothing unless the acting player replaces their action with one of a different type.
	 */
	public void prepare(IStep step, String playerId, PlayerAction newAction) {
		Game game = step.getGameState().getGame();
		ActingPlayer actingPlayer = game.getActingPlayer();
		PlayerAction oldAction = actingPlayer.getPlayerAction();
		if (playerId == null || !playerId.equals(actingPlayer.getPlayerId()) || oldAction == null || newAction == null
			|| oldAction.getType() == newAction.getType()) {
			return;
		}

		game.getFieldModel().clearDiceDecorations();

		// these are already logged when the action is changed
		GameMechanic mechanic = game.getMechanic(Mechanic.Type.GAME);
		if (!mechanic.isActivationWithoutDeclaredAction(oldAction) && !newAction.forceLog()) {
			step.getResult().addReport(new ReportPlayerAction(playerId, newAction));
		}
	}
}
