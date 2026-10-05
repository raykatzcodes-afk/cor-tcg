package com.cortcg.ui;

import com.cortcg.art.ArtMode;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Writes art templates for making CoR TCG card art: crop or paint over them so art lands where the card shows it.
 * <ul>
 * <li>{@code main-art-1280x720.png}: the art window on a normal card (16:9; the whole image shows)</li>
 * <li>{@code foil-art-1000x1500.png}: the whole card face of a foil (2:3), with the bands the name, flavor text and
 * score cover</li>
 * <li>{@code cardback-placeholder.png}: a stand-in card back until the real one is made</li>
 * </ul>
 * Run from IntelliJ ("Art templates") or any way that runs a test-source main. Argument: output folder
 * (default {@code build/art-templates}).
 */
public final class ArtTemplates
{
	/** Foil art bands, shared with the in-game capture frame. */
	static final double TITLE_BAND_END = ArtMode.FOIL_TITLE_END;
	static final double FLAVOR_BAND_START = ArtMode.FOIL_FLAVOR_START;
	static final double FLAVOR_BAND_END = ArtMode.FOIL_FLAVOR_END;
	static final double SCORE_BAND_START = ArtMode.FOIL_SCORE_START;

	private ArtTemplates()
	{
	}

	public static void main(String[] args) throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		File out = new File(args.length > 0 ? args[0] : "build/art-templates");
		if (!out.isDirectory() && !out.mkdirs())
		{
			throw new IllegalStateException("Can't create " + out.getAbsolutePath());
		}
		write(mainArt(), new File(out, "main-art-1280x720.png"));
		write(foilArt(), new File(out, "foil-art-1000x1500.png"));
		write(cardBack(), new File(out, "cardback-placeholder.png"));
		write(backdrop(), new File(out, "art-backdrop-placeholder.png"));
		System.out.println("Art templates written to " + out.getAbsolutePath());
	}

	/**
	 * A stand-in for the CoR backdrop tiled down the sides of narrow in-game captures: dark red with gold diagonal
	 * stripes and "CoR". Tiles seamlessly (the stripes repeat exactly across the edges).
	 */
	static BufferedImage backdrop()
	{
		int s = 256;
		BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(new Color(48, 14, 14));
		g.fillRect(0, 0, s, s);
		g.setColor(new Color(212, 175, 55, 40));
		g.setStroke(new BasicStroke(10));
		int step = s / 4;
		for (int i = -s; i <= 2 * s; i += step)
		{
			g.drawLine(i, 0, i - s, s);
		}
		g.setFont(new Font(Font.SERIF, Font.BOLD, 56));
		FontMetrics fm = g.getFontMetrics();
		g.setColor(new Color(212, 175, 55, 90));
		g.drawString("CoR", (s - fm.stringWidth("CoR")) / 2, s / 2 + fm.getAscent() / 3);
		g.dispose();
		return img;
	}

	/** The normal card's art window: everything shows, letterboxed if the shape isn't 16:9. */
	static BufferedImage mainArt()
	{
		int w = 1280;
		int h = 720;
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = start(img, new Color(40, 52, 80), new Color(16, 20, 32));
		grid(g, w, h, 80);
		g.setColor(new Color(255, 255, 255, 120));
		g.setStroke(new BasicStroke(3));
		g.drawLine(w / 2 - 40, h / 2, w / 2 + 40, h / 2);
		g.drawLine(w / 2, h / 2 - 40, w / 2, h / 2 + 40);
		label(g, "MAIN ART  1280 x 720  (16:9)", w / 2, h / 2 - 90, 56, Color.WHITE);
		label(g, "The whole image shows on the card", w / 2, h / 2 + 90, 36, new Color(220, 220, 220));
		label(g, "Other shapes get black bars", w / 2, h / 2 + 140, 30, new Color(170, 170, 170));
		g.dispose();
		return img;
	}

	/** A foil's full-card art, with the bands that text covers marked. */
	static BufferedImage foilArt()
	{
		int w = 1000;
		int h = 1500;
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = start(img, new Color(90, 50, 110), new Color(20, 14, 30));
		grid(g, w, h, 100);
		band(g, w, 0, (int) (h * TITLE_BAND_END), "CARD NAME COVERS THIS");
		band(g, w, (int) (h * FLAVOR_BAND_START), (int) (h * FLAVOR_BAND_END), "FLAVOR TEXT (up to ~4 lines)");
		band(g, w, (int) (h * SCORE_BAND_START), h, "SCORE COVERS THIS");
		int safeTop = (int) (h * ArtMode.FOIL_SAFE_TOP);
		int safeBottom = (int) (h * ArtMode.FOIL_SAFE_BOTTOM);
		g.setColor(new Color(120, 255, 160, 160));
		g.setStroke(new BasicStroke(6, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {24, 16}, 0));
		g.drawRect(60, safeTop, w - 120, safeBottom - safeTop);
		label(g, "FOIL ART  1000 x 1500  (2:3)", w / 2, safeTop + 120, 56, Color.WHITE);
		label(g, "Keep faces and the subject", w / 2, (safeTop + safeBottom) / 2 + 10, 44, new Color(160, 255, 190));
		label(g, "inside the green box", w / 2, (safeTop + safeBottom) / 2 + 66, 44, new Color(160, 255, 190));
		label(g, "Edges may be trimmed slightly", w / 2, safeBottom - 40, 30, new Color(200, 200, 200));
		g.dispose();
		return img;
	}

	/** A plain stand-in card back. */
	static BufferedImage cardBack()
	{
		int w = 1000;
		int h = 1500;
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = start(img, new Color(60, 20, 20), new Color(15, 6, 6));
		Color gold = new Color(212, 175, 55);
		g.setColor(gold);
		g.setStroke(new BasicStroke(18));
		g.drawRoundRect(50, 50, w - 100, h - 100, 70, 70);
		g.setStroke(new BasicStroke(4));
		g.drawRoundRect(90, 90, w - 180, h - 180, 50, 50);
		label(g, "CoR", w / 2, h / 2 - 40, 240, gold);
		label(g, "TRADING CARD GAME", w / 2, h / 2 + 120, 56, new Color(235, 215, 150));
		label(g, "placeholder card back", w / 2, h - 160, 32, new Color(150, 120, 90));
		g.dispose();
		return img;
	}

	private static Graphics2D start(BufferedImage img, Color top, Color bottom)
	{
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setPaint(new GradientPaint(0, 0, top, 0, img.getHeight(), bottom));
		g.fillRect(0, 0, img.getWidth(), img.getHeight());
		return g;
	}

	private static void grid(Graphics2D g, int w, int h, int step)
	{
		g.setColor(new Color(255, 255, 255, 28));
		g.setStroke(new BasicStroke(1));
		for (int x = step; x < w; x += step)
		{
			g.drawLine(x, 0, x, h);
		}
		for (int y = step; y < h; y += step)
		{
			g.drawLine(0, y, w, y);
		}
	}

	private static void band(Graphics2D g, int w, int top, int bottom, String text)
	{
		g.setColor(new Color(255, 80, 80, 90));
		g.fillRect(0, top, w, bottom - top);
		label(g, text, w / 2, (top + bottom) / 2 + 14, 38, new Color(255, 210, 210));
	}

	private static void label(Graphics2D g, String text, int centerX, int baseline, int size, Color color)
	{
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, size));
		FontMetrics fm = g.getFontMetrics();
		int x = centerX - fm.stringWidth(text) / 2;
		g.setColor(new Color(0, 0, 0, 160));
		g.drawString(text, x + 3, baseline + 3);
		g.setColor(color);
		g.drawString(text, x, baseline);
	}

	private static void write(BufferedImage img, File file) throws Exception
	{
		if (!ImageIO.write(img, "png", file))
		{
			throw new IllegalStateException("No PNG writer for " + file);
		}
	}
}
