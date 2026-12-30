package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.Team;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.util.UtilServerTimer;

import java.util.EnumSet;
import java.util.Set;

/**
 * Pauses and resumes the turn clock of the coach whose turn it is.
 * <p>
 * In contrast to {@link UtilServerTimer} this also works while an action is resolved in a turn mode of its own, e.g. a
 * dump-off or a pass block, so no time is lost or charged to the wrong coach there.
 */
public class TurnClockService {

	private static final Set<TurnMode> TURN_MODES = EnumSet.of(TurnMode.REGULAR, TurnMode.BLITZ, TurnMode.INTERCEPTION,
		TurnMode.PASS_BLOCK, TurnMode.DUMP_OFF, TurnMode.DUMP_OFF_PASS_BLOCK, TurnMode.BOMB_HOME, TurnMode.BOMB_AWAY,
		TurnMode.BOMB_HOME_BLITZ, TurnMode.BOMB_AWAY_BLITZ, TurnMode.SELECT_BLITZ_TARGET, TurnMode.SELECT_GAZE_TARGET,
		TurnMode.SELECT_BLOCK_KIND, TurnMode.SAFE_PAIR_OF_HANDS, TurnMode.TRICKSTER, TurnMode.RAIDING_PARTY,
		TurnMode.HIT_AND_RUN, TurnMode.THEN_I_STARTED_BLASTIN, TurnMode.PLACE_CARRIED_PLAYER);

	/**
	 * @return the team whose turn it is, even while the opponent is the acting team to resolve a part of an action
	 */
	public Team findTurnTeam(Game game) {
		switch (game.getTurnMode()) {
			case PASS_BLOCK:
			case TRICKSTER:
				return game.getOtherTeam(game.getActingTeam());
			case THEN_I_STARTED_BLASTIN:
				// after a failed roll the opponent selects the target
				return game.playingTeamHasActingPLayer() ? game.getActingTeam() : game.getOtherTeam(game.getActingTeam());
			case BOMB_HOME:
			case BOMB_HOME_BLITZ:
				return game.getTeamHome();
			case BOMB_AWAY:
			case BOMB_AWAY_BLITZ:
				return game.getTeamAway();
			default:
				return game.getActingTeam();
		}
	}

	public void pause(GameState gameState) {
		long currentTimeMillis = System.currentTimeMillis();
		if (gameState.getTurnTimeStarted() > 0 && isDuringTurn(gameState.getGame())) {
			gameState.getGame().setTurnTime(currentTimeMillis - gameState.getTurnTimeStarted());
		}
		UtilServerTimer.stopTurnTimer(gameState, currentTimeMillis);
	}

	/**
	 * Does nothing if the clock is already running or no turn is being played.
	 */
	public void resume(GameState gameState) {
		Game game = gameState.getGame();
		if (gameState.getTurnTimeStarted() == 0 && isDuringTurn(game)) {
			gameState.setTurnTimeStarted(System.currentTimeMillis() - game.getTurnTime());
		}
	}

	/**
	 * Lets the clock run unless the opponent is the one to act while no dialog is shown.
	 */
	public void update(GameState gameState) {
		Game game = gameState.getGame();
		if (game.getTurnMode() == TurnMode.DUMP_OFF || findTurnTeam(game) != game.getActingTeam()) {
			pause(gameState);
		} else {
			resume(gameState);
		}
	}

	private boolean isDuringTurn(Game game) {
		return game.getStarted() != null && game.getFinished() == null && TURN_MODES.contains(game.getTurnMode());
	}
}
