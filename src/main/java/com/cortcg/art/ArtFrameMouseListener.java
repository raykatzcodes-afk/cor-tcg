package com.cortcg.art;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.client.input.MouseAdapter;

/**
 * Lets the player move the card art frame (drag inside it) and resize it (drag an edge or corner), keeping its
 * card shape, on screen, and above {@link CaptureFrame#minWidth}. Only left-button presses on the frame are
 * taken; everything else (camera, other clicks) still reaches the game.
 */
@Singleton
public class ArtFrameMouseListener extends MouseAdapter
{
	private final Client client;
	private final ArtCaptureService captureService;
	/** what the current drag grabbed, or null when not dragging */
	private CaptureFrame.Handle dragging;
	private Point dragStart;
	private Rectangle frameAtStart;

	@Inject
	ArtFrameMouseListener(Client client, ArtCaptureService captureService)
	{
		this.client = client;
		this.captureService = captureService;
	}

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		if (!captureService.isFrameVisible() || !SwingUtilities.isLeftMouseButton(e))
		{
			return e;
		}
		Point p = toCanvas(e);
		Rectangle frame = framePixels();
		CaptureFrame.Handle handle = CaptureFrame.hit(frame, p.x, p.y);
		if (handle == null)
		{
			return e;
		}
		dragging = handle;
		dragStart = p;
		frameAtStart = frame;
		e.consume();
		return e;
	}

	@Override
	public MouseEvent mouseDragged(MouseEvent e)
	{
		ArtMode mode = captureService.getMode();
		if (dragging == null || mode == null)
		{
			return e;
		}
		Point p = toCanvas(e);
		int w = client.getCanvasWidth();
		int h = client.getCanvasHeight();
		Rectangle moved = CaptureFrame.drag(frameAtStart, dragging, p.x - dragStart.x, p.y - dragStart.y, mode.aspect(),
			w, h, CaptureFrame.minWidth(mode));
		captureService.setFrame(moved, w, h);
		e.consume();
		return e;
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e)
	{
		if (dragging == null)
		{
			return e;
		}
		dragging = null;
		e.consume();
		return e;
	}

	@Override
	public MouseEvent mouseClicked(MouseEvent e)
	{
		// a click on the frame shouldn't walk or interact in game
		if (captureService.isFrameVisible() && SwingUtilities.isLeftMouseButton(e))
		{
			Point p = toCanvas(e);
			if (CaptureFrame.hit(framePixels(), p.x, p.y) != null)
			{
				e.consume();
			}
		}
		return e;
	}

	private Rectangle framePixels()
	{
		return CaptureFrame.toPixels(captureService.currentFrame(), client.getCanvasWidth(), client.getCanvasHeight());
	}

	/** The mouse position in the game's own pixels, which differ from the window's in stretched mode. */
	private Point toCanvas(MouseEvent e)
	{
		if (!client.isStretchedEnabled())
		{
			return e.getPoint();
		}
		Dimension stretched = client.getStretchedDimensions();
		Dimension real = client.getRealDimensions();
		if (stretched == null || real == null || stretched.width <= 0 || stretched.height <= 0)
		{
			return e.getPoint();
		}
		return new Point(e.getX() * real.width / stretched.width, e.getY() * real.height / stretched.height);
	}
}
