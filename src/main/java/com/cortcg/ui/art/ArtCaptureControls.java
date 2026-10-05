package com.cortcg.ui.art;

import com.cortcg.art.ArtCaptureService;
import com.cortcg.art.ArtMode;
import com.cortcg.art.ArtSubmissionStore;
import com.cortcg.ui.layout.SidebarLayout;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Client;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The sidebar's card art controls: start capturing, switch between main and foil art, snap, cancel, and open the
 * folder of saved submissions. Snapping opens {@link ArtSubmissionDialog}.
 */
@Singleton
public class ArtCaptureControls extends JPanel
{
	private final ArtCaptureService captureService;
	private final ArtSubmissionStore store;
	private final ArtSubmissionDialog dialog;
	private final Client client;

	private final JLabel heading = new JLabel("Card art");
	private final JLabel hint = new JLabel();
	private final JButton makeArt = new JButton("Make card art");
	private final JButton openFolder = new JButton("Open my submissions");
	private final JButton mainMode = new JButton("Main 16:9");
	private final JButton foilMode = new JButton("Foil 2:3");
	private final JButton snap = new JButton("Snap");
	private final JButton cancel = new JButton("Cancel");
	private final JPanel idleRow = new JPanel(new GridLayout(0, 1, 0, 6));
	private final JPanel captureRow = new JPanel(new GridLayout(0, 1, 0, 6));

	@Inject
	ArtCaptureControls(ArtCaptureService captureService, ArtSubmissionStore store, ArtSubmissionDialog dialog, Client client)
	{
		super(new BorderLayout(0, 6));
		this.captureService = captureService;
		this.store = store;
		this.dialog = dialog;
		this.client = client;
		setOpaque(false);
		setBorder(new EmptyBorder(0, 0, 4, 0));

		heading.setFont(FontManager.getRunescapeBoldFont());
		heading.setForeground(ColorScheme.BRAND_ORANGE);
		hint.setFont(FontManager.getRunescapeSmallFont());
		hint.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		for (JButton b : new JButton[] {makeArt, openFolder, mainMode, foilMode, snap, cancel})
		{
			SidebarLayout.stylePrimaryFooterButton(b);
		}
		makeArt.setToolTipText("Frame a shot of the game for a CoR card and suggest the card");
		openFolder.setToolTipText("Your saved art, to share in the CoR Discord");
		makeArt.addActionListener(e -> captureService.start(ArtMode.MAIN));
		openFolder.addActionListener(e -> store.openFolder());
		mainMode.addActionListener(e -> captureService.start(ArtMode.MAIN));
		foilMode.addActionListener(e -> captureService.start(ArtMode.FOIL));
		cancel.addActionListener(e -> captureService.cancel());
		snap.addActionListener(e -> snap());

		idleRow.setOpaque(false);
		idleRow.add(makeArt);
		idleRow.add(openFolder);

		JPanel modes = new JPanel(new GridLayout(1, 2, 6, 0));
		modes.setOpaque(false);
		modes.add(mainMode);
		modes.add(foilMode);
		JPanel actions = new JPanel(new GridLayout(1, 2, 6, 0));
		actions.setOpaque(false);
		actions.add(snap);
		actions.add(cancel);
		captureRow.setOpaque(false);
		captureRow.add(modes);
		captureRow.add(actions);

		JPanel top = new JPanel(new BorderLayout(0, 2));
		top.setOpaque(false);
		top.add(heading, BorderLayout.NORTH);
		top.add(hint, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);

		captureService.setChangeListener(() -> SwingUtilities.invokeLater(this::refresh));
		refresh();
	}

	/** Shows the idle or capturing buttons to match {@link ArtCaptureService}. Swing thread. */
	public void refresh()
	{
		ArtMode mode = captureService.getMode();
		remove(idleRow);
		remove(captureRow);
		if (mode == null)
		{
			hint.setText("<html>Snap a screenshot for a CoR card</html>");
			add(idleRow, BorderLayout.CENTER);
		}
		else
		{
			hint.setText("<html>Hide chat and menus, line up the shot, then Snap</html>");
			mainMode.setEnabled(mode != ArtMode.MAIN);
			foilMode.setEnabled(mode != ArtMode.FOIL);
			add(captureRow, BorderLayout.CENTER);
		}
		revalidate();
		repaint();
	}

	private void snap()
	{
		ArtMode mode = captureService.getMode();
		if (mode == null)
		{
			return;
		}
		snap.setEnabled(false);
		captureService.snap(art ->
		{
			// on the client thread: read the player's name here, then hand over to Swing
			String name = client.getLocalPlayer() == null ? "" : client.getLocalPlayer().getName();
			SwingUtilities.invokeLater(() ->
			{
				snap.setEnabled(true);
				dialog.show(this, art, mode, name);
			});
		});
	}
}
