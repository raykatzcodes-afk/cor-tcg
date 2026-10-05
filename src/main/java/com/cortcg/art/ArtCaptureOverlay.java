package com.cortcg.art;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Area;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * While capturing card art: dims the screen outside the frame, outlines it, and on foil art marks the bands the
 * card's text will cover. Hidden for the frame that is captured.
 */
public class ArtCaptureOverlay extends Overlay
{
	private static final Color DIM = new Color(0, 0, 0, 150);
	private static final Color FRAME = new Color(212, 175, 55);
	private static final Color TEXT_BAND = new Color(255, 80, 80, 60);
	private static final Color SAFE = new Color(120, 255, 160, 170);
	private static final int HANDLE_PX = 8;
	private static final Color SIDE_FILL = new Color(120, 30, 30, 110);

	private final Client client;
	private final ArtCaptureService captureService;

	@Inject
	ArtCaptureOverlay(Client client, ArtCaptureService captureService)
	{
		this.client = client;
		this.captureService = captureService;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(PRIORITY_HIGHEST);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		ArtMode mode = captureService.getMode();
		if (mode == null || !captureService.isFrameVisible())
		{
			return null;
		}
		int w = client.getCanvasWidth();
		int h = client.getCanvasHeight();
		Rectangle frame = CaptureFrame.toPixels(captureService.currentFrame(), w, h);

		Area dim = new Area(new Rectangle(0, 0, w, h));
		dim.subtract(new Area(frame));
		g.setColor(DIM);
		g.fill(dim);

		if (mode == ArtMode.FOIL)
		{
			band(g, frame, 0, ArtMode.FOIL_TITLE_END);
			band(g, frame, ArtMode.FOIL_FLAVOR_START, ArtMode.FOIL_FLAVOR_END);
			band(g, frame, ArtMode.FOIL_SCORE_START, 1);
			int top = frame.y + (int) (frame.height * ArtMode.FOIL_SAFE_TOP);
			int bottom = frame.y + (int) (frame.height * ArtMode.FOIL_SAFE_BOTTOM);
			g.setColor(SAFE);
			g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {8, 6}, 0));
			g.drawRect(frame.x + frame.width / 16, top, frame.width - frame.width / 8, bottom - top);
		}

		g.setColor(FRAME);
		g.setStroke(new BasicStroke(3));
		g.drawRect(frame.x, frame.y, frame.width, frame.height);
		drawHandles(g, frame);
		drawCardExtent(g, frame, mode);

		g.setFont(FontManager.getRunescapeBoldFont());
		String hint = mode.label + ": drag the sides to narrow, corners to resize, inside to move, then Snap in the sidebar";
		drawHint(g, hint, w / 2, Math.max(16, frame.y - 8));
		if (mode == ArtMode.FOIL)
		{
			g.setFont(FontManager.getRunescapeSmallFont());
			drawHint(g, "Keep faces in the green box; red bands get covered by text", w / 2,
				Math.min(h - 4, frame.y + frame.height + 16));
		}
		return null;
	}

	/** When the frame is narrower than the card, a dashed outline of the whole card: the sides get the CoR backdrop. */
	private static void drawCardExtent(Graphics2D g, Rectangle frame, ArtMode mode)
	{
		int cardW = (int) Math.round(frame.height * mode.aspect());
		if (frame.width >= cardW - 1)
		{
			return;
		}
		int x = frame.x + frame.width / 2 - cardW / 2;
		g.setColor(SIDE_FILL);
		g.fillRect(x, frame.y, frame.x - x, frame.height);
		g.fillRect(frame.x + frame.width, frame.y, x + cardW - frame.x - frame.width, frame.height);
		g.setColor(FRAME);
		g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {6, 6}, 0));
		g.drawRect(x, frame.y, cardW, frame.height);
		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics fm = g.getFontMetrics();
		String text = "CoR backdrop";
		int sideW = frame.x - x;
		if (sideW > fm.stringWidth(text) + 4)
		{
			g.setColor(Color.WHITE);
			g.drawString(text, x + (sideW - fm.stringWidth(text)) / 2, frame.y + frame.height / 2);
			g.drawString(text, frame.x + frame.width + (sideW - fm.stringWidth(text)) / 2, frame.y + frame.height / 2);
		}
	}

	/** Small squares on the corners and edge middles, where the frame can be grabbed to resize it. */
	private static void drawHandles(Graphics2D g, Rectangle frame)
	{
		int s = HANDLE_PX;
		int[] xs = {frame.x, frame.x + frame.width / 2, frame.x + frame.width};
		int[] ys = {frame.y, frame.y + frame.height / 2, frame.y + frame.height};
		for (int x : xs)
		{
			for (int y : ys)
			{
				if (x == xs[1] && y == ys[1])
				{
					continue;
				}
				g.setColor(Color.BLACK);
				g.fillRect(x - s / 2 - 1, y - s / 2 - 1, s + 2, s + 2);
				g.setColor(FRAME);
				g.fillRect(x - s / 2, y - s / 2, s, s);
			}
		}
	}

	private static void band(Graphics2D g, Rectangle frame, double from, double to)
	{
		int y = frame.y + (int) Math.round(frame.height * from);
		int bottom = frame.y + (int) Math.round(frame.height * to);
		g.setColor(TEXT_BAND);
		g.fillRect(frame.x, y, frame.width, bottom - y);
	}

	private static void drawHint(Graphics2D g, String text, int centerX, int baseline)
	{
		FontMetrics fm = g.getFontMetrics();
		int x = centerX - fm.stringWidth(text) / 2;
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, baseline + 1);
		g.setColor(Color.WHITE);
		g.drawString(text, x, baseline);
	}
}
