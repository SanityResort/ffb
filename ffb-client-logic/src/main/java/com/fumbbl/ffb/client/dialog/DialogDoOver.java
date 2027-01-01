package com.fumbbl.ffb.client.dialog;

import com.fumbbl.ffb.client.FantasyFootballClient;
import com.fumbbl.ffb.client.ui.swing.JButton;
import com.fumbbl.ffb.client.ui.swing.JComboBox;
import com.fumbbl.ffb.client.ui.swing.JLabel;
import com.fumbbl.ffb.dialog.DialogId;
import com.fumbbl.ffb.model.Team;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JPanel;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;

/**
 * Lets the coach controlling a shared replay select the coaches for the game the replay is turned into.
 */
public class DialogDoOver extends Dialog implements ActionListener {

	private final int position;
	private final JComboBox<String> homeCoachBox;
	private final JComboBox<String> awayCoachBox;
	private final JButton startButton;
	private final JButton cancelButton;
	private boolean confirmed;

	public DialogDoOver(FantasyFootballClient client, int position, List<String> joinedCoaches) {
		super(client, "Do Over", false);
		this.position = position;

		String[] coaches = joinedCoaches.stream().sorted(String::compareToIgnoreCase).toArray(String[]::new);
		homeCoachBox = new JComboBox<>(dimensionProvider(), coaches);
		awayCoachBox = new JComboBox<>(dimensionProvider(), coaches);
		startButton = new JButton(dimensionProvider(), "Start", 'S');
		cancelButton = new JButton(dimensionProvider(), "Cancel", 'C');

		Team teamHome = client.getGame().getTeamHome();
		Team teamAway = client.getGame().getTeamAway();
		preselectCoaches(joinedCoaches, teamHome.getCoach(), teamAway.getCoach());

		JPanel coachPanel = new JPanel(new GridLayout(2, 2, 5, 5));
		coachPanel.add(new JLabel(dimensionProvider(), teamHome.getName()));
		coachPanel.add(homeCoachBox);
		coachPanel.add(new JLabel(dimensionProvider(), teamAway.getName()));
		coachPanel.add(awayCoachBox);

		JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
		buttonPanel.add(startButton);
		buttonPanel.add(cancelButton);

		JPanel mainPanel = new JPanel();
		mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
		mainPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
		mainPanel.add(textPanel("The replay ends for everyone and continues as a test game from the shown position,"));
		mainPanel.add(textPanel("which is always right before the activation of a player."));
		mainPanel.add(textPanel("Select the coaches for both teams, all other coaches become spectators."));
		mainPanel.add(Box.createVerticalStrut(5));
		mainPanel.add(coachPanel);
		mainPanel.add(Box.createVerticalStrut(5));
		mainPanel.add(buttonPanel);

		homeCoachBox.addActionListener(this);
		awayCoachBox.addActionListener(this);
		startButton.addActionListener(this);
		cancelButton.addActionListener(this);
		updateStartButton();

		getContentPane().add(mainPanel);
		pack();
		setLocationToCenter();
	}

	private JPanel textPanel(String text) {
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		panel.add(new JLabel(dimensionProvider(), text));
		return panel;
	}

	private void preselectCoaches(List<String> joinedCoaches, String homeCoach, String awayCoach) {
		String selectedHome = joinedCoaches.contains(homeCoach) ? homeCoach : null;
		String selectedAway = joinedCoaches.contains(awayCoach) ? awayCoach : null;
		for (String coach : joinedCoaches) {
			if (coach.equals(selectedHome) || coach.equals(selectedAway)) {
				continue;
			}
			if (selectedHome == null) {
				selectedHome = coach;
			} else if (selectedAway == null) {
				selectedAway = coach;
			}
		}
		homeCoachBox.setSelectedItem(selectedHome);
		awayCoachBox.setSelectedItem(selectedAway);
	}

	private void updateStartButton() {
		startButton.setEnabled(getHomeCoach() != null && getAwayCoach() != null
			&& !getHomeCoach().equalsIgnoreCase(getAwayCoach()));
	}

	@Override
	public DialogId getId() {
		return DialogId.DO_OVER;
	}

	public int getPosition() {
		return position;
	}

	public String getHomeCoach() {
		return homeCoachBox.getSelectedItem();
	}

	public String getAwayCoach() {
		return awayCoachBox.getSelectedItem();
	}

	public boolean isConfirmed() {
		return confirmed;
	}

	@Override
	public void actionPerformed(ActionEvent event) {
		if (event.getSource() == startButton || event.getSource() == cancelButton) {
			confirmed = event.getSource() == startButton;
			getCloseListener().dialogClosed(this);
		} else {
			updateStartButton();
		}
	}
}
