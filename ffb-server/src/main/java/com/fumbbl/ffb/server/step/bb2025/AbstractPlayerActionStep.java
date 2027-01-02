package com.fumbbl.ffb.server.step.bb2025;

import com.fumbbl.ffb.model.Game;
import com.fumbbl.ffb.net.commands.ClientCommandBlock;
import com.fumbbl.ffb.server.GameState;
import com.fumbbl.ffb.server.step.AbstractStep;
import com.fumbbl.ffb.server.step.StepAction;
import com.fumbbl.ffb.server.util.bb2025.ActionTargetService;
import com.fumbbl.ffb.server.util.bb2025.BlockTargetService;
import com.fumbbl.ffb.server.util.bb2025.PassDeclarationService;
import com.fumbbl.ffb.server.util.bb2025.PlayerActionChangeService;
import com.fumbbl.ffb.util.bb2025.TurnActionLimitService;

/**
 * Base class for steps in which the coach declares or changes the action of the acting player or selects its target.
 * Holds the services needed to validate those commands.
 */
public abstract class AbstractPlayerActionStep extends AbstractStep {

	protected final TurnActionLimitService turnActionLimitService = new TurnActionLimitService();
	protected final PlayerActionChangeService playerActionChangeService = new PlayerActionChangeService();
	protected final ActionTargetService actionTargetService = new ActionTargetService();
	protected final BlockTargetService blockTargetService = new BlockTargetService();
	protected final BlitzTargetValidator blitzTargetValidator = new BlitzTargetValidator();
	protected final PassDeclarationService passDeclarationService = new PassDeclarationService();

	protected AbstractPlayerActionStep(GameState gameState) {
		super(gameState);
	}

	protected AbstractPlayerActionStep(GameState gameState, StepAction defaultStepResult) {
		super(gameState, defaultStepResult);
	}

	/**
	 * @return true if the acting player may perform the requested block, which has to be made against the declared target
	 * during a blitz
	 */
	protected boolean isBlockAllowed(ClientCommandBlock blockCommand) {
		Game game = getGameState().getGame();
		return blockCommandValidator.isValid(getGameState(), blockCommand)
			&& blitzTargetValidator.isValid(getGameState(), blockCommand)
			&& blockTargetService.isValidTarget(game, blockCommand.getDefenderId())
			&& blockTargetService.canUseAttack(game, blockCommand);
	}
}
