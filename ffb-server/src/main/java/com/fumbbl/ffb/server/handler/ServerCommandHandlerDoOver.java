package com.fumbbl.ffb.server.handler;

import com.fumbbl.ffb.net.NetCommandId;
import com.fumbbl.ffb.net.ServerStatus;
import com.fumbbl.ffb.net.commands.ClientCommandDoOver;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameCache;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.request.ServerRequestLoadDoOver;
import com.fumbbl.ffb.server.util.DoOverService;
import org.eclipse.jetty.websocket.api.Session;

/**
 * Handles the request of the coach controlling a shared replay to turn it into a test game.
 */
public class ServerCommandHandlerDoOver extends ServerCommandHandler {

	protected ServerCommandHandlerDoOver(FantasyFootballServer server) {
		super(server);
	}

	@Override
	public NetCommandId getId() {
		return NetCommandId.CLIENT_DO_OVER;
	}

	@Override
	public boolean handleCommand(ReceivedCommand receivedCommand) {
		ClientCommandDoOver request = (ClientCommandDoOver) receivedCommand.getCommand();
		Session session = receivedCommand.getSession();
		if (!getServer().getReplaySessionManager().hasControl(session)) {
			return true;
		}

		DoOverService service = new DoOverService(getServer());
		if (!service.isValid(request, session)) {
			getServer().getCommunication().sendStatus(session, ServerStatus.DO_OVER_UNAVAILABLE, null);
			return true;
		}

		long gameId = service.replayedGameId(session);
		GameState replayedGame = loadGame(gameId);
		if (replayedGame == null) {
			// game has been moved out of the db - request it from the backup service
			getServer().getRequestProcessor().add(new ServerRequestLoadDoOver(gameId, request, session));
		} else {
			service.convert(request, session, replayedGame);
		}
		return true;
	}

	private GameState loadGame(long gameId) {
		GameCache gameCache = getServer().getGameCache();
		GameState cachedGame = gameCache.getGameStateById(gameId);
		if (cachedGame == null) {
			return gameCache.queryFromDb(gameId);
		}
		// others might still use the cached game, so it must not be changed
		GameState copy = new GameState(getServer());
		return copy.initFrom(copy.getGame().getRules(), cachedGame.toJsonValue());
	}
}
