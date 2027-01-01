package com.fumbbl.ffb;

/**
 * @author Kalimar
 */
public enum ClientMode implements INamedObject {

	PLAYER("player", "-player"), SPECTATOR("spectator", "-spectator"), REPLAY("replay", "-replay"),
	/** playing a test game that was created from a replay, cannot be requested on the command line */
	DO_OVER("doOver", null);

	private final String fName;
	private final String fArgument;

	ClientMode(String pName, String pArgument) {
		fName = pName;
		fArgument = pArgument;
	}

	public String getName() {
		return fName;
	}

	public String getArgument() {
		return fArgument;
	}

	/**
	 * @return true if the coach controls a team in a running game
	 */
	public boolean isPlaying() {
		return this == PLAYER || this == DO_OVER;
	}

}
