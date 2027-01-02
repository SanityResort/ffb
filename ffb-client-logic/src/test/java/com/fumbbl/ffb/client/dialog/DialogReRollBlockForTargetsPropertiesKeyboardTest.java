package com.fumbbl.ffb.client.dialog;

import com.fumbbl.ffb.PlayerState;
import com.fumbbl.ffb.ReRollSource;
import com.fumbbl.ffb.ReRollSources;
import com.fumbbl.ffb.ReRolledAction;
import com.fumbbl.ffb.ReRolledActions;
import com.fumbbl.ffb.client.ClientLayout;
import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.LayoutSettings;
import com.fumbbl.ffb.client.PitchDimensionProvider;
import com.fumbbl.ffb.dialog.DialogReRollBlockForTargetsPropertiesParameter;
import com.fumbbl.ffb.model.BlockRollProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DialogReRollBlockForTargetsPropertiesKeyboardTest {

	private static final String TARGET_ID = "target";

	private IDialogCloseListener listener;

	@BeforeEach
	void setUp() {
		listener = mock(IDialogCloseListener.class);
	}

	@Test
	void savageBlowShortcutWithoutSelectedDieLeavesDialogOpen() {
		DialogReRollBlockForTargetsProperties dialog = dialog(2, 1, 2);

		press(dialog, KeyEvent.VK_S);

		verifyNoInteractions(listener);
		assertNull(dialog.getReRollSource());
	}

	@Test
	void savageBlowShortcutReRollsSelectedDie() {
		DialogReRollBlockForTargetsProperties dialog = dialog(2, 1, 2);
		dialog.anyDiceCheckBoxes.get(TARGET_ID).get(1).setSelected(true);

		press(dialog, KeyEvent.VK_S);

		verify(listener).dialogClosed(dialog);
		assertEquals(ReRollSources.SAVAGE_BLOW, dialog.getReRollSource());
		assertEquals(Collections.singletonList(1), dialog.getAnyDiceIndexes());
	}

	@Test
	void savageBlowShortcutReRollsSingleDieWithoutSelection() {
		DialogReRollBlockForTargetsProperties dialog = dialog(1, 1);

		press(dialog, KeyEvent.VK_S);

		verify(listener).dialogClosed(dialog);
		assertEquals(ReRollSources.SAVAGE_BLOW, dialog.getReRollSource());
		assertEquals(Collections.singletonList(0), dialog.getAnyDiceIndexes());
	}

	private DialogReRollBlockForTargetsProperties dialog(int nrOfDice, int... blockRoll) {
		FantasyFootballClient client = mock(FantasyFootballClient.class, RETURNS_DEEP_STUBS);
		when(client.getUserInterface().getPitchDimensionProvider()).thenReturn(
			new PitchDimensionProvider(new LayoutSettings(ClientLayout.LANDSCAPE, 1.0)));
		when(client.getUserInterface().getIconCache().getDiceIcon(anyInt(), any()))
			.thenReturn(new BufferedImage(35, 35, BufferedImage.TYPE_INT_ARGB));

		BlockRollProperties roll = new BlockRollProperties(TARGET_ID, new PlayerState(PlayerState.STANDING), 1);
		roll.setNrOfDice(nrOfDice);
		roll.setBlockRoll(blockRoll);
		roll.setOwnChoice(true);
		roll.setReRollSources(Collections.singletonMap(ReRolledActions.MULTI_BLOCK_DICE.getName(),
			ReRollSources.SAVAGE_BLOW.getName()));
		Map<ReRolledAction, ReRollSource> sources =
			Collections.singletonMap(ReRolledActions.MULTI_BLOCK_DICE, ReRollSources.SAVAGE_BLOW);

		return new DialogReRollBlockForTargetsProperties(client,
			new DialogReRollBlockForTargetsPropertiesParameter("attacker", Collections.singletonList(roll)),
			Collections.singletonMap(TARGET_ID, sources)) {
			@Override
			public IDialogCloseListener getCloseListener() {
				return listener;
			}
		};
	}

	private void press(DialogReRollBlockForTargetsProperties dialog, int key) {
		KeyEvent event = new KeyEvent(dialog, KeyEvent.KEY_PRESSED, 0, 0, key, KeyEvent.CHAR_UNDEFINED);
		for (KeyListener keyListener : dialog.getKeyListeners()) {
			keyListener.keyPressed(event);
		}
	}
}
