package com.fumbbl.ffb.client;

import com.fumbbl.ffb.ClientMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GameTitleTest {

	@Test
	void doOverGamesAreNamedEvenThoughTheyAreTestGames() {
		assertTrue(title(ClientMode.DO_OVER).startsWith("FantasyFootball Do Over home vs away"));
	}

	@Test
	void otherTestGamesKeepTheirTitle() {
		assertTrue(title(ClientMode.PLAYER).startsWith("FantasyFootball test home vs away"));
	}

	private String title(ClientMode mode) {
		GameTitle title = new GameTitle();
		title.setClientMode(mode);
		title.setHomeCoach("home");
		title.setAwayCoach("away");
		title.setTesting(true);
		return title.toString();
	}
}
