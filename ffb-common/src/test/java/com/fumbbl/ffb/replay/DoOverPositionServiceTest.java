package com.fumbbl.ffb.replay;

import com.fumbbl.ffb.TurnMode;
import com.fumbbl.ffb.dialog.DialogStartGameParameter;
import com.fumbbl.ffb.model.change.ModelChange;
import com.fumbbl.ffb.model.change.ModelChangeId;
import com.fumbbl.ffb.model.change.ModelChangeList;
import com.fumbbl.ffb.net.commands.ServerCommand;
import com.fumbbl.ffb.net.commands.ServerCommandModelSync;
import com.fumbbl.ffb.report.ReportList;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static com.fumbbl.ffb.replay.DoOverPositionService.NO_POSITION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DoOverPositionServiceTest {

	private final DoOverPositionService service = new DoOverPositionService();

	private final ServerCommand turnStart = sync(change(ModelChangeId.GAME_SET_DIALOG_PARAMETER, null),
		change(ModelChangeId.GAME_SET_TURN_MODE, TurnMode.REGULAR));
	private final ServerCommand activation = sync(change(ModelChangeId.ACTING_PLAYER_SET_PLAYER_ID, "player"));
	private final ServerCommand move = sync(change(ModelChangeId.ACTING_PLAYER_SET_CURRENT_MOVE, 1));
	private final ServerCommand deactivation = sync(change(ModelChangeId.ACTING_PLAYER_SET_PLAYER_ID, null));

	private final List<ServerCommand> commands =
		Arrays.asList(turnStart, activation, move, deactivation, activation, move);

	@Test
	void positionRightBeforeAnActivationIsKept() {
		assertEquals(1, service.findPosition(commands, 1));
		assertEquals(4, service.findPosition(commands, 4));
	}

	@Test
	void positionDuringAnActivationIsMovedBeforeIt() {
		assertEquals(1, service.findPosition(commands, 2));
		assertEquals(1, service.findPosition(commands, 3));
		assertEquals(4, service.findPosition(commands, 6));
	}

	@Test
	void thereIsNoPositionBeforeTheFirstTurn() {
		assertEquals(NO_POSITION, service.findPosition(commands, 0));
	}

	@Test
	void openDialogPreventsPosition() {
		ServerCommand dialog = sync(change(ModelChangeId.GAME_SET_DIALOG_PARAMETER, new DialogStartGameParameter()));

		assertEquals(NO_POSITION, service.findPosition(Arrays.asList(turnStart, dialog, activation), 2));
	}

	@Test
	void otherTurnModesPreventPosition() {
		ServerCommand blitz = sync(change(ModelChangeId.GAME_SET_TURN_MODE, TurnMode.BLITZ));

		assertEquals(NO_POSITION, service.findPosition(Arrays.asList(turnStart, blitz, activation), 2));
	}

	@Test
	void onlyExactPositionsAreValid() {
		assertTrue(service.isValidPosition(commands, 1));
		assertTrue(service.isValidPosition(commands, 4));
		for (int position : new int[]{-1, 0, 2, 3, 5, 6, 7}) {
			assertFalse(service.isValidPosition(commands, position), "position " + position);
		}
	}

	private static ModelChange change(ModelChangeId id, Object value) {
		return new ModelChange(id, null, value);
	}

	private static ServerCommand sync(ModelChange... changes) {
		ModelChangeList changeList = new ModelChangeList();
		Arrays.stream(changes).forEach(changeList::add);
		return new ServerCommandModelSync(changeList, new ReportList(), null, null, 0, 0);
	}
}
