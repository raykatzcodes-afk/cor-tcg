package com.cortcg.art;

import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;

/**
 * Where the capture frame sits on the game screen, and how a captured game frame is cropped to it. Kept as
 * fractions of the screen so it works at any window size, and in stretched mode where the captured image and
 * the overlay can differ in pixels.
 */
public final class CaptureFrame
{
	/** The frame fills at most this share of the screen's width and height, centred. */
	static final double MAX_WIDTH_SHARE = 0.86;
	static final double MAX_HEIGHT_SHARE = 0.78;

	private CaptureFrame()
	{
	}

	/** The frame for {@code mode} on a {@code screenW} x {@code screenH} screen, as fractions (0..1) of it. */
	public static Rectangle2D.Double fractions(ArtMode mode, int screenW, int screenH)
	{
		if (screenW <= 0 || screenH <= 0)
		{
			return new Rectangle2D.Double(0, 0, 0, 0);
		}
		double maxW = screenW * MAX_WIDTH_SHARE;
		double maxH = screenH * MAX_HEIGHT_SHARE;
		double w = maxW;
		double h = w / mode.aspect();
		if (h > maxH)
		{
			h = maxH;
			w = h * mode.aspect();
		}
		double fw = w / screenW;
		double fh = h / screenH;
		return new Rectangle2D.Double((1 - fw) / 2, (1 - fh) / 2, fw, fh);
	}

	/** {@code fractions} applied to an image or screen {@code w} x {@code h}, in whole pixels inside it. */
	public static Rectangle toPixels(Rectangle2D.Double fractions, int w, int h)
	{
		int x = clamp((int) Math.round(fractions.x * w), 0, w);
		int y = clamp((int) Math.round(fractions.y * h), 0, h);
		int right = clamp((int) Math.round((fractions.x + fractions.width) * w), x, w);
		int bottom = clamp((int) Math.round((fractions.y + fractions.height) * h), y, h);
		return new Rectangle(x, y, right - x, bottom - y);
	}

	/** The size to save a {@code w} x {@code h} capture at: its own size, shrunk to fit {@code mode}'s maximum. */
	public static int[] savedSize(ArtMode mode, int w, int h)
	{
		double scale = Math.min(1.0, Math.min(mode.maxWidth / (double) w, mode.maxHeight / (double) h));
		return new int[] {Math.max(1, (int) Math.round(w * scale)), Math.max(1, (int) Math.round(h * scale))};
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}
}
