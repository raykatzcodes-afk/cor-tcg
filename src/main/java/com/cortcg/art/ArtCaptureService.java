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
	private final Client client;
	private final DrawManager drawManager;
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
			BufferedImage art = crop(ImageUtil.bufferedImageFromImage(second), frame, m);
			mode = null;
			snapping = false;
			changed();
			onCaptured.accept(art);
		}));
	}

	/** {@code frame} (fractions) cut out of {@code screen} and shrunk to {@code mode}'s maximum size if bigger. */
	static BufferedImage crop(BufferedImage screen, Rectangle2D.Double frame, ArtMode mode)
	{
		Rectangle px = CaptureFrame.toPixels(frame, screen.getWidth(), screen.getHeight());
		int[] size = CaptureFrame.savedSize(mode, Math.max(1, px.width), Math.max(1, px.height));
		BufferedImage out = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(screen, 0, 0, size[0], size[1], px.x, px.y, px.x + px.width, px.y + px.height, null);
		g.dispose();
		return out;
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
