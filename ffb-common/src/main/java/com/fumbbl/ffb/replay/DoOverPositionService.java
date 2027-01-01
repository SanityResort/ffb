package com.fumbbl.ffb.replay;

import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.model.change.ModelChange;
import com.fumbbl.ffb.model.change.ModelChangeId;
import com.fumbbl.ffb.net.commands.ServerCommand;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the positions of a replay a game can be continued from. A position is the number of commands applied to reach
 * it.
 * <p>
 * Replays do not contain the internal state of the server, so a game can only be continued where that state is known.
 * That is the case whenever a coach has to select the next player to activate during a regular turn. The model looks
 * the same at some other points, e.g. while a turn is about to end, hence a position only counts if the next thing that
 * happened in the original game was the activation of a player.
 */
public class DoOverPositionService {

	/**
	 * Returned if there is no position to continue from.
	 */
	public static final int NO_POSITION = -1;

	private static final Set<ModelChangeId> IRRELEVANT_CHANGES = EnumSet.of(
		ModelChangeId.FIELD_MODEL_ADD_FIELD_MARKER,
		ModelChangeId.FIELD_MODEL_REMOVE_FIELD_MARKER,
		ModelChangeId.FIELD_MODEL_ADD_PLAYER_MARKER,
		ModelChangeId.FIELD_MODEL_REMOVE_PLAYER_MARKER,
		ModelChangeId.GAME_SET_ADMIN_MODE,
		ModelChangeId.GAME_SET_CONCESSION_POSSIBLE,
		ModelChangeId.GAME_SET_TIMEOUT_ENFORCED,
		ModelChangeId.GAME_SET_TIMEOUT_POSSIBLE,
		ModelChangeId.SKETCH_UPDATE
	);

	/**
	 * Returns the last position not after the given one the game can be continued from.
	 *
	 * @param commands complete list of replay commands
	 * @param position number of commands applied to reach the currently shown state
	 * @return the position or {@link #NO_POSITION}
	 */
	public int findPosition(List<ServerCommand> commands, int position) {
		TurnState turnState = new TurnState();
		int result = NO_POSITION;
		for (int i = 0; i < commands.size(); i++) {
			ServerCommand command = commands.get(i);
			if (!isRelevant(command)) {
				continue;
			}
			if (turnState.isSelectingPlayer() && activatesPlayer(command)) {
				result = i;
			}
			if (i >= position) {
				// this command has not been applied yet, it is only needed to check if the current position is valid
				break;
			}
			turnState.apply(command);
		}
		return result;
	}

	/**
	 * @return true if the game can be continued at exactly that position
	 */
	public boolean isValidPosition(List<ServerCommand> commands, int position) {
		return position > 0 && position < commands.size() && findPosition(commands, position) == position;
	}

	private boolean isRelevant(ServerCommand command) {
		switch (command.getId()) {
			case SERVER_ADD_PLAYER:
			case SERVER_REMOVE_PLAYER:
			case SERVER_ZAP_PLAYER:
			case SERVER_UNZAP_PLAYER:
				return true;
			case SERVER_MODEL_SYNC:
				ServerCommandModelSync modelSync = (ServerCommandModelSync) command;
				return modelSync.getReportList().size() > 0 || Arrays.stream(modelSync.getModelChanges().getChanges())
					.anyMatch(change -> !IRRELEVANT_CHANGES.contains(change.getChangeId()));
			default:
				return false;
		}
	}

	private boolean activatesPlayer(ServerCommand command) {
		if (!(command instanceof ServerCommandModelSync)) {
			return false;
		}
		ModelChange[] changes = ((ServerCommandModelSync) command).getModelChanges().getChanges();
		return Arrays.stream(changes).anyMatch(change ->
			change.getChangeId() == ModelChangeId.ACTING_PLAYER_SET_PLAYER_ID && change.getValue() != null)
			&& Arrays.stream(changes).noneMatch(change ->
			change.getChangeId() == ModelChangeId.GAME_SET_HOME_PLAYING
				|| change.getChangeId() == ModelChangeId.GAME_SET_HALF
				|| change.getChangeId() == ModelChangeId.TURN_DATA_SET_TURN_NR);
	}

	private static class TurnState {
		private TurnMode turnMode = TurnMode.START_GAME;
		private boolean playerActing;
		private boolean dialogShown = true;
		private boolean waitingForOpponent;
		private boolean finished;

		private boolean isSelectingPlayer() {
			return turnMode == TurnMode.REGULAR && !playerActing && !dialogShown && !waitingForOpponent && !finished;
		}

		private void apply(ServerCommand command) {
			if (!(command instanceof ServerCommandModelSync)) {
				return;
			}
			for (ModelChange change : ((ServerCommandModelSync) command).getModelChanges().getChanges()) {
				Object value = change.getValue();
				switch (change.getChangeId()) {
					case GAME_SET_TURN_MODE:
						turnMode = (TurnMode) value;
						break;
					case ACTING_PLAYER_SET_PLAYER_ID:
						playerActing = value != null;
						break;
					case GAME_SET_DIALOG_PARAMETER:
						dialogShown = value != null;
						break;
					case GAME_SET_WAITING_FOR_OPPONENT:
						waitingForOpponent = Boolean.TRUE.equals(value);
						break;
					case GAME_SET_FINISHED:
						finished = value != null;
						break;
					default:
						break;
				}
			}
		}
	}
}
