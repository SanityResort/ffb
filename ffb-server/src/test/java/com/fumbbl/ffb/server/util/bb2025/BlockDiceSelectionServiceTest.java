package com.fumbbl.ffb.server.util.bb2025;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockDiceSelectionServiceTest {

	private static final int[] ROLL = {1, 3};

	private final BlockDiceSelectionService service = new BlockDiceSelectionService();

	@Test
	void acceptsIndexesOfRolledDiceOnly() {
		assertTrue(service.isPartOfRoll(0, ROLL));
		assertTrue(service.isPartOfRoll(1, ROLL));
		assertFalse(service.isPartOfRoll(-1, ROLL));
		assertFalse(service.isPartOfRoll(2, ROLL));
		assertFalse(service.isPartOfRoll(0, null));
	}

	@Test
	void acceptsDistinctSelectionOfRolledDice() {
		assertTrue(service.arePartOfRoll(new int[]{1}, ROLL));
		assertTrue(service.arePartOfRoll(new int[]{1, 0}, ROLL));
	}

	@Test
	void rejectsMissingRepeatedAndUnknownDice() {
		assertFalse(service.arePartOfRoll(null, ROLL));
		assertFalse(service.arePartOfRoll(new int[0], ROLL));
		assertFalse(service.arePartOfRoll(new int[]{1, 1}, ROLL));
		assertFalse(service.arePartOfRoll(new int[]{0, 2}, ROLL));
	}
}
