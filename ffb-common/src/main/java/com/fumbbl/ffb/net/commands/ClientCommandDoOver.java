package com.fumbbl.ffb.net.commands;

import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import com.fumbbl.ffb.factory.IFactorySource;
import com.fumbbl.ffb.json.IJsonOption;
import com.fumbbl.ffb.json.UtilJson;
import com.fumbbl.ffb.net.NetCommandId;

/**
 * Sent by the coach controlling a shared replay to turn that replay into a test game. The position is the number of
 * replay commands that make up the state the new game starts with.
 */
public class ClientCommandDoOver extends ClientCommand {

	private int position;
	private String homeCoach;
	private String awayCoach;

	public ClientCommandDoOver() {
		super();
	}

	public ClientCommandDoOver(int position, String homeCoach, String awayCoach) {
		this.position = position;
		this.homeCoach = homeCoach;
		this.awayCoach = awayCoach;
	}

	public NetCommandId getId() {
		return NetCommandId.CLIENT_DO_OVER;
	}

	public int getPosition() {
		return position;
	}

	public String getHomeCoach() {
		return homeCoach;
	}

	public String getAwayCoach() {
		return awayCoach;
	}

	// JSON serialization

	public JsonObject toJsonValue() {
		JsonObject jsonObject = super.toJsonValue();
		IJsonOption.REPLAY_TO_COMMAND_NR.addTo(jsonObject, position);
		IJsonOption.TEAM_HOME_COACH.addTo(jsonObject, homeCoach);
		IJsonOption.TEAM_AWAY_COACH.addTo(jsonObject, awayCoach);
		return jsonObject;
	}

	public ClientCommandDoOver initFrom(IFactorySource source, JsonValue jsonValue) {
		super.initFrom(source, jsonValue);
		JsonObject jsonObject = UtilJson.toJsonObject(jsonValue);
		position = IJsonOption.REPLAY_TO_COMMAND_NR.getFrom(source, jsonObject);
		homeCoach = IJsonOption.TEAM_HOME_COACH.getFrom(source, jsonObject);
		awayCoach = IJsonOption.TEAM_AWAY_COACH.getFrom(source, jsonObject);
		return this;
	}

}
