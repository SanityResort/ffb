package com.fumbbl.ffb.server.request;

import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.FantasyFootballException;
import com.fumbbl.ffb.net.commands.ClientCommandDoOver;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.ServerUrlProperty;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.net.commands.InternalServerCommandDoOverLoaded;
import com.fumbbl.ffb.server.util.UtilServerHttpClient;
import com.fumbbl.ffb.util.StringTool;
import org.eclipse.jetty.websocket.api.Session;

/**
 * Loads a replayed game from the backup service to create a new game from it. The loaded game is not added to the cache
 * and the result is always reported, even if the game could not be loaded.
 */
public class ServerRequestLoadDoOver extends ServerRequest {

	private final long gameId;
	private final ClientCommandDoOver request;
	private final Session session;

	public ServerRequestLoadDoOver(long gameId, ClientCommandDoOver request, Session session) {
		this.gameId = gameId;
		this.request = request;
		this.session = session;
	}

	@Override
	public void process(ServerRequestProcessor requestProcessor) {
		FantasyFootballServer server = requestProcessor.getServer();
		GameState replayedGame = null;
		try {
			setRequestUrl(StringTool.bind(ServerUrlProperty.BACKUP_URL_LOAD.url(server.getProperties()), gameId));
			String jsonString = UtilServerHttpClient.fetchPage(getRequestUrl());
			if (StringTool.isProvided(jsonString)) {
				JsonValue jsonValue = JsonValue.readFrom(jsonString);
				if ((jsonValue != null) && !jsonValue.isNull()) {
					GameState gameState = new GameState(server);
					replayedGame = gameState.initFrom(gameState.getGame().getRules(), jsonValue);
				}
			}
		} catch (Exception exception) {
			server.getDebugLog().log(gameId, new FantasyFootballException("Unable to load replay for Do Over", exception));
		}
		server.getCommunication().handleCommand(
			new ReceivedCommand(new InternalServerCommandDoOverLoaded(request, replayedGame), session));
	}

}
