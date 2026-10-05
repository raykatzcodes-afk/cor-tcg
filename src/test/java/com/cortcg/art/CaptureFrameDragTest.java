package com.cortcg.art;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.cortcg.art.CaptureFrame.Handle;
import java.awt.Rectangle;
import org.junit.Test;

public class CaptureFrameDragTest
{
	private static final int SW = 1600;
	private static final int SH = 900;
	private static final double MAIN = ArtMode.MAIN.aspect();
	private static final double FOIL = ArtMode.FOIL.aspect();

	private static void assertShape(Rectangle r, double aspect)
	{
		assertEquals(aspect, r.width / (double) r.height, 0.02);
	}

	private static void assertOnScreen(Rectangle r)
	{
		assertTrue(r + " off screen", r.x >= 0 && r.y >= 0 && r.x + r.width <= SW && r.y + r.height <= SH);
	}

	@Test
	public void pressesGrabCornersThenEdgesThenTheInside()
	{
		Rectangle f = new Rectangle(400, 200, 640, 360);
		assertEquals(Handle.NW, CaptureFrame.hit(f, 402, 198));
		assertEquals(Handle.SE, CaptureFrame.hit(f, 1040, 560));
		assertEquals(Handle.E, CaptureFrame.hit(f, 1045, 380));
		assertEquals(Handle.N, CaptureFrame.hit(f, 700, 205));
		assertEquals(Handle.MOVE, CaptureFrame.hit(f, 700, 380));
		assertNull(CaptureFrame.hit(f, 100, 100));
	}

	@Test
	public void sideEdgesNarrowDownToHalfTheCardAndNoWiderThanIt()
	{
		Rectangle f = new Rectangle(400, 200, 640, 360);
		Rectangle r = CaptureFrame.drag(f, Handle.E, -200, 0, MAIN, SW, SH, 320);
		assertEquals(new Rectangle(400, 200, 440, 360), r);
		// stops at half the card's width
		r = CaptureFrame.drag(f, Handle.W, 5000, 0, MAIN, SW, SH, 320);
		assertEquals(320, r.width);
		assertEquals(f.x + f.width, r.x + r.width);
		assertEquals(f.height, r.height);
		// and can't go wider than the card
		r = CaptureFrame.drag(new Rectangle(400, 200, 400, 360), Handle.E, 5000, 0, MAIN, SW, SH, 320);
		assertEquals(640, r.width);
	}

	@Test
	public void topAndBottomEdgesScaleTheFrameKeepingItsShape()
	{
		Rectangle full = new Rectangle(400, 200, 640, 360);
		Rectangle r = CaptureFrame.drag(full, Handle.N, 0, -90, MAIN, SW, SH, 320);
		assertEquals(full.y + full.height, r.y + r.height);
		assertEquals(450, r.height);
		assertShape(r, MAIN);
		assertEquals(full.getCenterX(), r.getCenterX(), 1);

		// a narrowed frame keeps its narrow shape when scaled
		Rectangle narrow = new Rectangle(500, 200, 320, 360);
		r = CaptureFrame.drag(narrow, Handle.S, 0, 90, MAIN, SW, SH, 320);
		assertEquals(450, r.height);
		assertEquals(400, r.width);
	}

	@Test
	public void aNarrowFrameStillMakesACardNoSmallerThanTheMinimum()
	{
		Rectangle narrow = new Rectangle(500, 200, 320, 360);
		Rectangle r = CaptureFrame.drag(narrow, Handle.SE, -5000, -5000, MAIN, SW, SH, 320);
		// card width at this height is height * 16/9; that must stay >= 320
		assertTrue(r.height * MAIN >= 320 - 1);
		assertEquals(narrow.width / (double) narrow.height, r.width / (double) r.height, 0.02);
	}

	@Test
	public void draggingACornerHoldsTheOppositeCorner()
	{
		Rectangle f = new Rectangle(500, 150, 300, 450);
		Rectangle r = CaptureFrame.drag(f, Handle.NW, -100, -30, FOIL, SW, SH, 200);
		assertEquals(f.x + f.width, r.x + r.width);
		assertEquals(f.y + f.height, r.y + r.height);
		assertShape(r, FOIL);
	}

	@Test
	public void framesStayOnScreenAndNoSmallerThanTheMinimum()
	{
		Rectangle f = new Rectangle(400, 200, 640, 360);
		Rectangle huge = CaptureFrame.drag(f, Handle.SE, 5000, 5000, MAIN, SW, SH, 320);
		assertOnScreen(huge);
		assertShape(huge, MAIN);
		Rectangle tiny = CaptureFrame.drag(f, Handle.SE, -5000, -5000, MAIN, SW, SH, 320);
		assertEquals(320, tiny.width);
		assertShape(tiny, MAIN);
		Rectangle moved = CaptureFrame.drag(f, Handle.MOVE, -5000, 5000, MAIN, SW, SH, 320);
		assertEquals(0, moved.x);
		assertEquals(SH - f.height, moved.y);
		assertEquals(f.width, moved.width);
		for (Handle h : Handle.values())
		{
			assertOnScreen(CaptureFrame.drag(f, h, 3000, -3000, MAIN, SW, SH, 320));
			assertOnScreen(CaptureFrame.drag(f, h, -3000, 3000, MAIN, SW, SH, 320));
		}
	}

	@Test
	public void aScreenSmallerThanTheMinimumStillFits()
	{
		Rectangle f = new Rectangle(10, 10, 100, 150);
		Rectangle r = CaptureFrame.drag(f, Handle.SE, 0, 0, FOIL, 160, 200, 200);
		assertTrue(r.width <= 160 && r.y + r.height <= 200);
	}

	@Test
	public void fractionsRoundTrip()
	{
		Rectangle f = new Rectangle(400, 200, 640, 360);
		assertEquals(f, CaptureFrame.toPixels(CaptureFrame.toFractions(f, SW, SH), SW, SH));
	}
}
