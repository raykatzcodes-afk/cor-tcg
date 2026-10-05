package com.cortcg.ui;

import com.cortcg.catalog.CardCatalogService;
import com.cortcg.catalog.CardDefinition;
import com.cortcg.catalog.RarityMath;
import com.cortcg.ui.card.CardFaceDrawRequest;
import com.cortcg.ui.card.FoilFx;
import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * Draws every card in the bundled {@code cards.json} with the plugin's own card renderer, so card art can be
 * checked without launching the game. For each card: {@code <name>.png} (normal) and {@code <name>-foil.png}
 * (the full-art foil if it has foil art, otherwise the gold foil frame). Also the card back and a
 * {@code contact-sheet.png} of the whole set.
 * <p>
 * Run from IntelliJ ("Card previews") or any way that runs a test-source main. Argument: output folder
 * (default {@code build/card-previews}). Cards drawn at 2x the in-game size.
 */
public final class CardPreview
{
	static final int WIDTH = SharedCardRenderer.DEFAULT_CARD_WIDTH * 2;
	static final int HEIGHT = SharedCardRenderer.DEFAULT_CARD_HEIGHT * 2;
	private static final String BUNDLED_PREFIX = "bundled:";
	private static final int SHEET_GAP = 16;
	private static final int SHEET_COLUMNS = 6;

	private CardPreview()
	{
	}

	public static void main(String[] args) throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		File out = new File(args.length > 0 ? args[0] : "build/card-previews");
		if (!out.isDirectory() && !out.mkdirs())
		{
			throw new IllegalStateException("Can't create " + out.getAbsolutePath());
		}

		List<CardDefinition> cards = CardCatalogService.read(new Gson());
		List<BufferedImage> sheet = new ArrayList<>();
		List<String> missing = new ArrayList<>();
		for (CardDefinition card : cards)
		{
			BufferedImage art = loadBundled(card.getImageUrl(), card.getName(), missing);
			BufferedImage foilArt = loadBundled(card.getFoilImagePath(), card.getName() + " (foil)", missing);
			BufferedImage normal = render(card, art, false);
			BufferedImage foil = render(card, foilArt != null ? foilArt : art, true);
			String slug = slug(card.getName());
			write(normal, new File(out, slug + ".png"));
			write(foil, new File(out, slug + "-foil.png"));
			sheet.add(normal);
			sheet.add(foil);
		}

		BufferedImage back = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = back.createGraphics();
		SharedCardRenderer.drawCardBack(g, new Rectangle(0, 0, WIDTH, HEIGHT), false,
			loadBundled(SharedCardRenderer.CARD_BACK_PATH, "card back", missing));
		g.dispose();
		write(back, new File(out, "cardback.png"));
		sheet.add(back);

		write(contactSheet(sheet), new File(out, "contact-sheet.png"));
		System.out.println("Drew " + cards.size() + " cards to " + out.getAbsolutePath());
		for (String m : missing)
		{
			System.out.println("  missing art: " + m);
		}
	}

	/** One card face, as the pack reveal would draw it (no wear, so the art is easy to judge). */
	static BufferedImage render(CardDefinition card, BufferedImage art, boolean foil)
	{
		RarityMath.Tier tier = RarityMath.tierFromLabel(card.getTierLabel());
		String artKey = foil && card.getFoilImagePath() != null ? card.getFoilImagePath() : card.getImageUrl();
		CardFaceDrawRequest.Builder req = CardFaceDrawRequest.builder()
			.card(card)
			.art(art)
			.artKey(art == null ? null : artKey)
			.foil(foil)
			.rarityColor(tier.getColor())
			.tierLabel(tier.getLabel())
			.useFoilAdjustedScore(foil);
		if (foil)
		{
			req.foilFx(FoilFx.foilFxFromPulledAt(0L, FoilFx.DEFAULT_SPARKLE_COUNT, card.getName(), tier.getLabel(),
				tier.getColor()));
		}
		return SharedCardRenderer.renderFace(WIDTH, HEIGHT, req.build());
	}

	/** Art bundled with the plugin, at full size; null (and noted) when the card names art that isn't there. */
	static BufferedImage loadBundled(String path, String what, List<String> missing) throws Exception
	{
		if (path == null || path.isBlank())
		{
			return null;
		}
		String trimmed = path.trim();
		if (!trimmed.startsWith(BUNDLED_PREFIX))
		{
			missing.add(what + ": " + trimmed + " (only bundled: art can be previewed)");
			return null;
		}
		String resource = "/com/cortcg/" + trimmed.substring(BUNDLED_PREFIX.length());
		try (InputStream in = CardPreview.class.getResourceAsStream(resource))
		{
			if (in == null)
			{
				missing.add(what + ": " + resource);
				return null;
			}
			return ImageIO.read(in);
		}
	}

	static BufferedImage contactSheet(List<BufferedImage> faces)
	{
		int columns = Math.min(SHEET_COLUMNS, Math.max(1, faces.size()));
		int rows = (faces.size() + columns - 1) / columns;
		int w = SHEET_GAP + columns * (WIDTH + SHEET_GAP);
		int h = SHEET_GAP + rows * (HEIGHT + SHEET_GAP);
		BufferedImage sheet = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = sheet.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(new Color(30, 30, 30));
		g.fillRect(0, 0, w, h);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		for (int i = 0; i < faces.size(); i++)
		{
			int x = SHEET_GAP + (i % columns) * (WIDTH + SHEET_GAP);
			int y = SHEET_GAP + (i / columns) * (HEIGHT + SHEET_GAP);
			g.drawImage(faces.get(i), x, y, null);
		}
		g.dispose();
		return sheet;
	}

	static String slug(String name)
	{
		String s = name == null ? "card" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
		s = s.replaceAll("^-+|-+$", "");
		return s.isEmpty() ? "card" : s;
	}

	private static void write(BufferedImage img, File file) throws Exception
	{
		if (!ImageIO.write(img, "png", file))
		{
			throw new IllegalStateException("No PNG writer for " + file);
		}
	}
}
