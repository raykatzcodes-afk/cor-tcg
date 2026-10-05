package com.cortcg.art;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.util.ImageUtil;

/**
 * Card art capture: while active, {@link ArtCaptureOverlay} frames part of the game screen; {@link #snap} grabs the
 * next clean game frame (with the frame hidden), the same way RuneLite's Screenshot plugin does, and crops it to
 * the frame. Only reads what this client draws; nothing leaves the computer.
 */
@Singleton
public class ArtCaptureService
{
	/** tiled down the sides of card art captured narrower than the card; replace the file to change it */
	static final String BACKDROP_RESOURCE = "/com/cortcg/images/art-backdrop.png";

	private final Client client;
	private final DrawManager drawManager;
	private BufferedImage backdrop;
	/** what is being framed, or null when not capturing */
	private volatile ArtMode mode;
	/** set while a snap waits for a frame without the overlay */
	private volatile boolean snapping;
	/** the frame as fractions of the screen; players move and resize it */
	private volatile Rectangle2D.Double frame = new Rectangle2D.Double();
	private volatile Runnable changeListener;

	@Inject
	ArtCaptureService(Client client, DrawManager drawManager)
	{
		this.client = client;
		this.drawManager = drawManager;
	}

	/** Called (on any thread) when capture starts, stops or changes mode. */
	public void setChangeListener(Runnable listener)
	{
		changeListener = listener;
	}

	/** Starts (or switches) capture with a fresh frame of {@code artMode}'s shape in the middle of the screen. */
	public void start(ArtMode artMode)
	{
		frame = CaptureFrame.fractions(artMode, client.getCanvasWidth(), client.getCanvasHeight());
		mode = artMode;
		changed();
	}

	/** Moves or resizes the frame to {@code px} on a {@code screenW} x {@code screenH} screen. */
	void setFrame(Rectangle px, int screenW, int screenH)
	{
		frame = CaptureFrame.toFractions(px, screenW, screenH);
	}

	public void cancel()
	{
		mode = null;
		snapping = false;
		changed();
	}

	public boolean isActive()
	{
		return mode != null;
	}

	public ArtMode getMode()
	{
		return mode;
	}

	/** Whether the overlay should draw its frame right now. */
	boolean isFrameVisible()
	{
		return mode != null && !snapping;
	}

	/** The frame on the current screen, as fractions of it. */
	Rectangle2D.Double currentFrame()
	{
		return mode == null ? new Rectangle2D.Double() : frame;
	}

	/**
	 * Captures the framed part of the game screen and ends capture mode.
	 * @param onCaptured gets the cropped art, on the client's draw thread; keep it quick and hand UI work to Swing
	 */
	public void snap(Consumer<BufferedImage> onCaptured)
	{
		ArtMode m = mode;
		if (m == null || snapping)
		{
			return;
		}
		Rectangle2D.Double frame = currentFrame();
		snapping = true;
		// the next frame may already be drawn with the overlay on it, so use the one after
		drawManager.requestNextFrameListener(first -> drawManager.requestNextFrameListener(second ->
		{
			BufferedImage art = crop(ImageUtil.bufferedImageFromImage(second), frame, m, backdrop());
			mode = null;
			snapping = false;
			changed();
			onCaptured.accept(art);
		}));
	}

	/**
	 * Card art from {@code frame} (fractions) of {@code screen}: the full card shape at the capture's height (shrunk to
	 * {@code mode}'s maximum), the capture in the middle, and {@code backdrop} tiled down the sides when the capture
	 * is narrower than the card.
	 */
	static BufferedImage crop(BufferedImage screen, Rectangle2D.Double frame, ArtMode mode, BufferedImage backdrop)
	{
		Rectangle px = CaptureFrame.toPixels(frame, screen.getWidth(), screen.getHeight());
		int srcW = Math.max(1, px.width);
		int srcH = Math.max(1, px.height);
		int[] size = CaptureFrame.savedSize(mode, srcH);
		int outW = size[0];
		int outH = size[1];
		BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

		int shotW = (int) Math.round(srcW * outH / (double) srcH);
		if (shotW < outW)
		{
			tile(g, backdrop, outW, outH);
		}
		// a capture a hair wider than the card (rounding) is trimmed evenly off both sides
		int trim = Math.max(0, (int) Math.round((shotW - outW) * srcH / (double) outH / 2));
		int drawW = Math.min(shotW, outW);
		int x = (outW - drawW) / 2;
		g.drawImage(screen, x, 0, x + drawW, outH, px.x + trim, px.y, px.x + srcW - trim, px.y + srcH, null);
		g.dispose();
		return out;
	}

	/** Covers the image with {@code backdrop}, tiles sized to a third of its height; dark grey if there's no backdrop. */
	private static void tile(Graphics2D g, BufferedImage backdrop, int w, int h)
	{
		if (backdrop == null)
		{
			g.setColor(new java.awt.Color(30, 24, 24));
			g.fillRect(0, 0, w, h);
			return;
		}
		int tile = Math.max(16, h / 3);
		int tileW = Math.max(1, tile * backdrop.getWidth() / Math.max(1, backdrop.getHeight()));
		for (int y = 0; y < h; y += tile)
		{
			for (int x = 0; x < w; x += tileW)
			{
				g.drawImage(backdrop, x, y, tileW, tile, null);
			}
		}
	}

	/** The CoR backdrop texture for the sides of narrow captures; null if it's missing. */
	private BufferedImage backdrop()
	{
		BufferedImage b = backdrop;
		if (b == null)
		{
			try
			{
				b = ImageUtil.loadImageResource(ArtCaptureService.class, BACKDROP_RESOURCE);
			}
			catch (RuntimeException ex)
			{
				b = null;
			}
			backdrop = b;
		}
		return b;
	}

	private void changed()
	{
		Runnable listener = changeListener;
		if (listener != null)
		{
			listener.run();
		}
	}
}
