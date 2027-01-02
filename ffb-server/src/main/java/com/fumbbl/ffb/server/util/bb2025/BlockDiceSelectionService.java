package com.fumbbl.ffb.server.util.bb2025;

import com.fumbbl.ffb.ReRollSource;
import com.fumbbl.ffb.ReRolledActions;
import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.model.property.NamedProperties;

import java.util.Arrays;

/**
 * Tells if block dice selected by a client are part of the block roll in question and which re-roll sources need a
 * single block die to be selected.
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

	/**
	 * @return true if the source belongs to a skill that re-rolls a single block die
	 */
	public boolean isSingleBlockDieSource(Game game, ReRollSource reRollSource) {
		return reRollSource != null && game.getRules().getSkillFactory().getSkills().stream()
			.filter(skill -> skill.hasSkillProperty(NamedProperties.canRerollSingleBlockDie))
			.anyMatch(skill -> skill.getRerollSource(ReRolledActions.SINGLE_BLOCK_DIE) == reRollSource);
	}
}
