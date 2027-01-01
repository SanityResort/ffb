package com.fumbbl.ffb.net.commands;

import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.ClientMode;
import com.fumbbl.ffb.FactoryType.FactoryContext;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.json.IJsonOption;
import com.fumbbl.ffb.json.UtilJson;
import com.fumbbl.ffb.net.NetCommandId;

/**
 * Tells a client that the shared replay it is part of has been terminated and continues as a test game. The mode is
 * either {@link ClientMode#DO_OVER} for coaches controlling a team or {@link ClientMode#SPECTATOR}.
 */
public class ServerCommandDoOver extends ServerCommand {

	private long gameId;
	private ClientMode clientMode;

	public ServerCommandDoOver() {
	}

	public ServerCommandDoOver(long gameId, ClientMode clientMode) {
		this.gameId = gameId;
		this.clientMode = clientMode;
	}

	public NetCommandId getId() {
		return NetCommandId.SERVER_DO_OVER;
	}

	public long getGameId() {
		return gameId;
	}

	public ClientMode getClientMode() {
		return clientMode;
	}

	@Override
	public boolean isReplayable() {
		return false;
	}

	@Override
	public FactoryContext getContext() {
		return FactoryContext.APPLICATION;
	}

	// JSON serialization

	public JsonObject toJsonValue() {
		JsonObject jsonObject = new JsonObject();
		IJsonOption.NET_COMMAND_ID.addTo(jsonObject, getId());
		IJsonOption.COMMAND_NR.addTo(jsonObject, getCommandNr());
		IJsonOption.GAME_ID.addTo(jsonObject, gameId);
		IJsonOption.CLIENT_MODE.addTo(jsonObject, clientMode);
		return jsonObject;
	}

	public ServerCommandDoOver initFrom(IFactorySource source, JsonValue jsonValue) {
		JsonObject jsonObject = UtilJson.toJsonObject(jsonValue);
		UtilNetCommand.validateCommandId(this, (NetCommandId) IJsonOption.NET_COMMAND_ID.getFrom(source, jsonObject));
		setCommandNr(IJsonOption.COMMAND_NR.getFrom(source, jsonObject));
		gameId = IJsonOption.GAME_ID.getFrom(source, jsonObject);
		clientMode = (ClientMode) IJsonOption.CLIENT_MODE.getFrom(source, jsonObject);
		return this;
	}
}
