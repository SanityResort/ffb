package com.fumbbl.ffb.test.service;

import com.fumbbl.ffb.FieldCoordinate;
import com.fumbbl.ffb.PlayerAction;
import com.fumbbl.ffb.model.RosterPosition;
import com.fumbbl.ffb.server.util.bb2025.PartnerPickUpService;
import com.fumbbl.ffb.skill.bb2025.special.IllCarryYou;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PartnerPickUpServiceTest extends PlayerActionTestBase {

	private static final String SKILL = "I'll Carry You";

	private final PartnerPickUpService service = new PartnerPickUpService();

	@BeforeEach
	void setUpPartners() {
		carryYou(ACTOR, IllCarryYou.VARIANT_CARRIER);
		carryYou(TEAM_MATE, IllCarryYou.VARIANT_CARRIED);
		act(PlayerAction.MOVE);
		game.getActingPlayer().setInitialAdjacentPartnerIds(new String[]{TEAM_MATE});
	}

	@Test
	void adjacentPartnerCanBePickedUp() {
		assertTrue(service.canPickUp(gameState));
	}

	@Test
	void pickUpRequiresAnActingPlayer() {
		game.getActingPlayer().setPlayerId(null);

		assertFalse(service.canPickUp(gameState));
	}

	@Test
	void partnerHasToBeAdjacentSinceTheStartOfTheActivation() {
		place(TEAM_MATE, 2, 7);
		assertFalse(service.canPickUp(gameState));

		place(TEAM_MATE, 6, 7);
		game.getActingPlayer().setInitialAdjacentPartnerIds(new String[0]);
		assertFalse(service.canPickUp(gameState));
	}

	@Test
	void carriedPartnerCanNotPickUpTheCarrier() {
		carryYou(ACTOR, IllCarryYou.VARIANT_CARRIED);
		carryYou(TEAM_MATE, IllCarryYou.VARIANT_CARRIER);

		assertFalse(service.canPickUp(gameState));
	}

	@Test
	void onlyOnePlayerIsCarried() {
		gameState.setCarriedPlayer(TEAM_MATE, state(TEAM_MATE), new FieldCoordinate(6, 7), false,
			new FieldCoordinate(7, 7));

		assertFalse(service.canPickUp(gameState));
	}

	private void carryYou(String playerId, String variant) {
		RosterPosition position = mock(RosterPosition.class);
		when(position.getSkillValue(skill(SKILL))).thenReturn(variant);
		player(playerId).updatePosition(position, false, game.getRules(), game.getId());
		give(playerId, SKILL);
	}
}
