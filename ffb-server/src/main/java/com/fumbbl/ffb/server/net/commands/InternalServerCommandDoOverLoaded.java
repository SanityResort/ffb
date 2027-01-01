package com.fumbbl.ffb.server.net.commands;

import com.eclipsesource.json.JsonObject;
import com.fumbbl.ffb.net.NetCommandId;
import com.fumbbl.ffb.net.commands.ClientCommandDoOver;
import com.fumbbl.ffb.server.GameState;

/**
 * Carries a replayed game that had to be loaded from the backup service before it can be continued. The game id is not
 * set in the super class, as the command must not be forwarded to a game.
 */
public class InternalServerCommandDoOverLoaded extends InternalServerCommand {

	private final ClientCommandDoOver request;
	private final GameState replayedGame;

	public InternalServerCommandDoOverLoaded(ClientCommandDoOver request, GameState replayedGame) {
		super();
		this.request = request;
		this.replayedGame = replayedGame;
	}

	@Override
	public NetCommandId getId() {
		return NetCommandId.INTERNAL_SERVER_DO_OVER_LOADED;
	}

	public ClientCommandDoOver getRequest() {
		return request;
	}

	/**
	 * @return the replayed game, null if it could not be loaded
	 */
	public GameState getReplayedGame() {
		return replayedGame;
	}

	// JSON serialization

	@Override
	public JsonObject toJsonValue() {
		// only used for logging, so the game itself is left out
		return super.toJsonValue();
	}
}
