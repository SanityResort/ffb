package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.IDialogParameter;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Player;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.util.UtilServerDialog;

/**
 * Shows and hides dialogs and controls the turn clock based on the team that has to decide: The clock runs while the
 * coach whose turn it is decides and is paused while waiting for the opponent.
 */
public class TurnDialogService {

	private final TurnClockService clockService = new TurnClockService();

	/**
	 * Shows a dialog the coach of the acting team has to answer.
	 */
	public void showDialog(GameState gameState, IDialogParameter dialogParameter) {
		showDialog(gameState, dialogParameter, gameState.getGame().getActingTeam());
	}

	/**
	 * Shows a dialog the coach of the given player has to answer.
	 */
	public void showDialog(GameState gameState, IDialogParameter dialogParameter, Player<?> decidingPlayer) {
		Game game = gameState.getGame();
		Team decidingTeam = game.getTeamHome().hasPlayer(decidingPlayer) ? game.getTeamHome() : game.getTeamAway();
		showDialog(gameState, dialogParameter, decidingTeam);
	}

	/**
	 * Shows a dialog the coach of the given team has to answer.
	 */
	public void showDialog(GameState gameState, IDialogParameter dialogParameter, Team decidingTeam) {
		Game game = gameState.getGame();
		boolean clockRuns = decidingTeam == clockService.findTurnTeam(game);
		boolean waitForOpponent = decidingTeam != game.getActingTeam();
		if (waitForOpponent || !clockRuns) {
			clockService.pause(gameState);
		}
		UtilServerDialog.showDialog(gameState, dialogParameter, waitForOpponent);
		if (!waitForOpponent) {
			game.setWaitingForOpponent(false);
		}
		if (clockRuns) {
			clockService.resume(gameState);
		}
	}

	public void hideDialog(GameState gameState) {
		UtilServerDialog.hideDialog(gameState);
		clockService.update(gameState);
	}
}
