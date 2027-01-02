package com.fumbbl.ffb.server.util.bb2025;

import java.util.Arrays;

/**
 * Tells if block dice selected by a client are part of the block roll in question.
 */
public class BlockDiceSelectionService {

	/**
	 * @return true if the index refers to one of the rolled dice
	 */
	public boolean isPartOfRoll(int dieIndex, int[] blockRoll) {
		return blockRoll != null && dieIndex >= 0 && dieIndex < blockRoll.length;
	}

	/**
	 * @return true if at least one index is given and all of them refer to different rolled dice
	 */
	public boolean arePartOfRoll(int[] diceIndexes, int[] blockRoll) {
		return diceIndexes != null && diceIndexes.length > 0
			&& Arrays.stream(diceIndexes).distinct().count() == diceIndexes.length
			&& Arrays.stream(diceIndexes).allMatch(dieIndex -> isPartOfRoll(dieIndex, blockRoll));
	}
}
