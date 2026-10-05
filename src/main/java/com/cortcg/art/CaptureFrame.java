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
	/** A new frame fills at most this share of the screen's width and height, centred; players resize it from there. */
	static final double MAX_WIDTH_SHARE = 0.6;
	static final double MAX_HEIGHT_SHARE = 0.6;
	/** How close (px) to an edge or corner a press grabs it rather than the inside. */
	public static final int GRAB_PX = 10;

	/** What a press on the frame grabbed: the inside (moves it), an edge or a corner (resize it). */
	public enum Handle
	{
		MOVE(0, 0), N(0, -1), S(0, 1), E(1, 0), W(-1, 0), NE(1, -1), NW(-1, -1), SE(1, 1), SW(-1, 1);

		/** direction the grabbed side moves in: -1 left/up, 1 right/down, 0 not at all */
		final int dx;
		final int dy;

		Handle(int dx, int dy)
		{
			this.dx = dx;
			this.dy = dy;
		}
	}

	private CaptureFrame()
	{
	}

	/** The smallest frame width (px) for {@code mode}, so the art isn't blurry on a card. */
	public static int minWidth(ArtMode mode)
	{
		return mode == ArtMode.MAIN ? 320 : 200;
	}

	/** What a press at ({@code x}, {@code y}) grabs on {@code frame}: corners first, then edges, then the inside; null if outside. */
	public static Handle hit(Rectangle frame, int x, int y)
	{
		Rectangle grab = new Rectangle(frame.x - GRAB_PX, frame.y - GRAB_PX, frame.width + 2 * GRAB_PX, frame.height + 2 * GRAB_PX);
		if (!grab.contains(x, y))
		{
			return null;
		}
		boolean left = Math.abs(x - frame.x) <= GRAB_PX;
		boolean right = Math.abs(x - (frame.x + frame.width)) <= GRAB_PX;
		boolean top = Math.abs(y - frame.y) <= GRAB_PX;
		boolean bottom = Math.abs(y - (frame.y + frame.height)) <= GRAB_PX;
		if (top && left)
		{
			return Handle.NW;
		}
		if (top && right)
		{
			return Handle.NE;
		}
		if (bottom && left)
		{
			return Handle.SW;
		}
		if (bottom && right)
		{
			return Handle.SE;
		}
		if (top)
		{
			return Handle.N;
		}
		if (bottom)
		{
			return Handle.S;
		}
		if (left)
		{
			return Handle.W;
		}
		if (right)
		{
			return Handle.E;
		}
		return frame.contains(x, y) ? Handle.MOVE : null;
	}

	/**
	 * {@code start} after dragging {@code handle} by ({@code dx}, {@code dy}) px: moved, or resized with its shape kept
	 * and the opposite side (or, for an edge, the middle of the other axis) held still. Always stays on the
	 * {@code screenW} x {@code screenH} screen and no smaller than {@code minW} wide (unless the screen is smaller).
	 */
	public static Rectangle drag(Rectangle start, Handle handle, int dx, int dy, double aspect, int screenW, int screenH, int minW)
	{
		if (handle == Handle.MOVE)
		{
			int x = clamp(start.x + dx, 0, Math.max(0, screenW - start.width));
			int y = clamp(start.y + dy, 0, Math.max(0, screenH - start.height));
			return new Rectangle(x, y, start.width, start.height);
		}

		// the point that stays put while resizing
		double ax = handle.dx > 0 ? start.x : handle.dx < 0 ? start.x + start.width : start.getCenterX();
		double ay = handle.dy > 0 ? start.y : handle.dy < 0 ? start.y + start.height : start.getCenterY();

		double wFromX = start.width + handle.dx * dx;
		double wFromY = (start.height + handle.dy * dy) * aspect;
		double w;
		if (handle.dx == 0)
		{
			w = wFromY;
		}
		else if (handle.dy == 0)
		{
			w = wFromX;
		}
		else
		{
			// a corner follows whichever way the mouse moved further
			w = Math.abs(dx) >= Math.abs(dy) * aspect ? wFromX : wFromY;
		}

		double roomX = handle.dx > 0 ? screenW - ax : handle.dx < 0 ? ax : 2 * Math.min(ax, screenW - ax);
		double roomY = handle.dy > 0 ? screenH - ay : handle.dy < 0 ? ay : 2 * Math.min(ay, screenH - ay);
		double maxW = Math.min(roomX, roomY * aspect);
		w = Math.max(Math.min(minW, maxW), Math.min(w, maxW));
		double h = w / aspect;

		double x = handle.dx > 0 ? ax : handle.dx < 0 ? ax - w : ax - w / 2;
		double y = handle.dy > 0 ? ay : handle.dy < 0 ? ay - h : ay - h / 2;
		return new Rectangle((int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h));
	}

	/** {@code px} on a {@code screenW} x {@code screenH} screen, as fractions of it. */
	public static Rectangle2D.Double toFractions(Rectangle px, int screenW, int screenH)
	{
		if (screenW <= 0 || screenH <= 0)
		{
			return new Rectangle2D.Double(0, 0, 0, 0);
		}
		return new Rectangle2D.Double(px.x / (double) screenW, px.y / (double) screenH,
			px.width / (double) screenW, px.height / (double) screenH);
	}

	/** A new frame for {@code mode} on a {@code screenW} x {@code screenH} screen, as fractions (0..1) of it. */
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
