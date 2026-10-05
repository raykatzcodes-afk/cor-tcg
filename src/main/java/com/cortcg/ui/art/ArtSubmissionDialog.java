package com.cortcg.ui.art;

import com.cortcg.art.ArtCaptureService;
import com.cortcg.art.ArtMode;
import com.cortcg.art.ArtSubmission;
import com.cortcg.art.ArtSubmissionStore;
import com.cortcg.catalog.CardDefinition;
import com.cortcg.catalog.RarityMath;
import com.cortcg.ui.SharedCardRenderer;
import com.cortcg.ui.card.CardFaceDrawRequest;
import com.cortcg.ui.card.FoilFx;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.ui.ColorScheme;

/**
 * After a snap: shows the captured art inside a real card face, takes the card name, a suggested rarity, flavor
 * text and the player's name, and saves it all with {@link ArtSubmissionStore}. Swing thread only.
 */
@Slf4j
@Singleton
public class ArtSubmissionDialog
{
	/** on-screen preview size (1.5x the in-game card) */
	static final int PREVIEW_W = SharedCardRenderer.DEFAULT_CARD_WIDTH * 3 / 2;
	static final int PREVIEW_H = SharedCardRenderer.DEFAULT_CARD_HEIGHT * 3 / 2;
	/** the saved card preview (2x) */
	static final int SAVED_W = SharedCardRenderer.DEFAULT_CARD_WIDTH * 2;
	static final int SAVED_H = SharedCardRenderer.DEFAULT_CARD_HEIGHT * 2;
	static final int MAX_NAME_LENGTH = 40;
	static final int MAX_FLAVOR_LENGTH = 160;

	private final ArtSubmissionStore store;
	private final ArtCaptureService captureService;
	private final ScheduledExecutorService executor;
	private JDialog open;

	@Inject
	ArtSubmissionDialog(ArtSubmissionStore store, ArtCaptureService captureService, ScheduledExecutorService executor)
	{
		this.store = store;
		this.captureService = captureService;
		this.executor = executor;
	}

	/** Opens the dialog for freshly captured {@code art}, closing any earlier one. */
	public void show(Component parent, BufferedImage art, ArtMode mode, String playerName)
	{
		if (open != null)
		{
			open.dispose();
		}
		Window owner = SwingUtilities.getWindowAncestor(parent);
		JDialog d = new JDialog(owner, "CoR TCG: new card art", java.awt.Dialog.ModalityType.MODELESS);
		open = d;

		JTextField name = new JTextField(20);
		JComboBox<String> rarity = new JComboBox<>();
		for (RarityMath.Tier tier : RarityMath.Tier.values())
		{
			rarity.addItem(tier.getLabel());
		}
		JTextArea flavor = new JTextArea(3, 20);
		flavor.setLineWrap(true);
		flavor.setWrapStyleWord(true);
		JTextField by = new JTextField(playerName == null ? "" : playerName, 20);
		JLabel preview = new JLabel();
		preview.setPreferredSize(new Dimension(PREVIEW_W, PREVIEW_H));

		Runnable redraw = () -> preview.setIcon(new ImageIcon(
			renderCard(art, mode, name.getText(), (String) rarity.getSelectedItem(), flavor.getText(), PREVIEW_W, PREVIEW_H)));
		onChange(name, redraw);
		onChange(flavor, redraw);
		rarity.addActionListener(e -> redraw.run());
		redraw.run();

		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.anchor = GridBagConstraints.WEST;
		c.fill = GridBagConstraints.HORIZONTAL;
		addRow(form, c, 0, "Card name", name);
		addRow(form, c, 1, "Suggested rarity", rarity);
		addRow(form, c, 2, "Flavor text", new JScrollPane(flavor));
		addRow(form, c, 3, "Your name", by);
		c.gridx = 0;
		c.gridy = 4;
		c.gridwidth = 2;
		JLabel note = new JLabel("<html><i>" + mode.label + ". Saved to your computer only: share it in the CoR"
			+ " Discord. Staff pick the final rarity and wording.</i></html>");
		note.setPreferredSize(new Dimension(260, 48));
		form.add(note, c);

		JButton save = new JButton("Save");
		JButton retake = new JButton("Retake");
		JButton close = new JButton("Cancel");
		save.addActionListener(e ->
		{
			String cardName = trimTo(name.getText(), MAX_NAME_LENGTH);
			if (cardName.isEmpty())
			{
				JOptionPane.showMessageDialog(d, "Give the card a name first.", "CoR TCG", JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			ArtSubmission submission = new ArtSubmission(cardName, (String) rarity.getSelectedItem(),
				trimTo(flavor.getText(), MAX_FLAVOR_LENGTH), trimTo(by.getText(), MAX_NAME_LENGTH), mode, LocalDate.now());
			BufferedImage card = renderCard(art, mode, cardName, submission.getSuggestedRarity(),
				submission.getFlavorText(), SAVED_W, SAVED_H);
			save.setEnabled(false);
			executor.execute(() -> saveInBackground(d, submission, art, card, save));
		});
		retake.addActionListener(e ->
		{
			d.dispose();
			captureService.start(mode);
		});
		close.addActionListener(e -> d.dispose());
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		buttons.add(close);
		buttons.add(retake);
		buttons.add(save);

		JPanel root = new JPanel(new BorderLayout(12, 12));
		root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		root.setBackground(ColorScheme.DARK_GRAY_COLOR);
		root.add(preview, BorderLayout.WEST);
		root.add(form, BorderLayout.CENTER);
		root.add(buttons, BorderLayout.SOUTH);
		d.setContentPane(root);
		d.pack();
		d.setLocationRelativeTo(owner);
		d.setVisible(true);
		name.requestFocusInWindow();
	}

	private void saveInBackground(JDialog d, ArtSubmission submission, BufferedImage art, BufferedImage card, JButton save)
	{
		try
		{
			String slug = store.save(submission, art, card);
			SwingUtilities.invokeLater(() ->
			{
				d.dispose();
				int choice = JOptionPane.showOptionDialog(null,
					"Saved \"" + submission.getCardName() + "\" as " + slug + "-" + submission.getMode().fileSuffix
						+ ".png.\nShare the files in the CoR Discord!",
					"CoR TCG", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
					new Object[] {"Open folder", "Done"}, "Open folder");
				if (choice == 0)
				{
					store.openFolder();
				}
			});
		}
		catch (Exception ex)
		{
			log.warn("CoR TCG: saving card art failed", ex);
			SwingUtilities.invokeLater(() ->
			{
				save.setEnabled(true);
				JOptionPane.showMessageDialog(d, "Couldn't save the art: " + ex.getMessage(), "CoR TCG",
					JOptionPane.ERROR_MESSAGE);
			});
		}
	}

	/** The captured art drawn into a card face, as the pack reveal would show it. */
	static BufferedImage renderCard(BufferedImage art, ArtMode mode, String name, String rarity, String flavor, int w, int h)
	{
		RarityMath.Tier tier = RarityMath.tierFromLabel(rarity);
		boolean foil = mode == ArtMode.FOIL;
		CardDefinition card = new CardDefinition();
		card.setName(name == null || name.trim().isEmpty() ? "Card name" : trimTo(name, MAX_NAME_LENGTH));
		card.setTierLabel(tier.getLabel());
		card.setExamine(flavor == null || flavor.trim().isEmpty() ? "Flavor text" : trimTo(flavor, MAX_FLAVOR_LENGTH));
		String artKey = "capture:" + System.identityHashCode(art);
		if (foil)
		{
			card.setFoilImagePath(artKey);
		}
		else
		{
			card.setImageUrl(artKey);
		}
		CardFaceDrawRequest.Builder req = CardFaceDrawRequest.builder()
			.card(card)
			.art(art)
			.artKey(artKey)
			.foil(foil)
			.rarityColor(tier.getColor())
			.tierLabel(tier.getLabel())
			.displayScore(0L);
		if (foil)
		{
			req.foilFx(FoilFx.foilFxFromPulledAt(0L, FoilFx.DEFAULT_SPARKLE_COUNT, card.getName(), tier.getLabel(),
				tier.getColor()));
		}
		return SharedCardRenderer.renderFace(w, h, req.build());
	}

	static String trimTo(String s, int max)
	{
		String t = s == null ? "" : s.trim().replaceAll("\\s+", " ");
		return t.length() > max ? t.substring(0, max).trim() : t;
	}

	private static void addRow(JPanel form, GridBagConstraints c, int row, String label, Component field)
	{
		c.gridx = 0;
		c.gridy = row;
		c.gridwidth = 1;
		c.weightx = 0;
		form.add(new JLabel(label), c);
		c.gridx = 1;
		c.weightx = 1;
		form.add(field, c);
	}

	private static void onChange(javax.swing.text.JTextComponent field, Runnable action)
	{
		field.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				action.run();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				action.run();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				action.run();
			}
		});
	}
}
