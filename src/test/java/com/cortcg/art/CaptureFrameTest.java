package com.cortcg.art;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import org.junit.Test;

public class CaptureFrameTest
{
	@Test
	public void framesHaveTheirArtShapeAndSitCentredOnScreen()
	{
		int[][] screens = {{1920, 1080}, {765, 503}, {2560, 1080}, {1080, 1920}};
		for (int[] s : screens)
		{
			for (ArtMode mode : ArtMode.values())
			{
				Rectangle2D.Double f = CaptureFrame.fractions(mode, s[0], s[1]);
				double w = f.width * s[0];
				double h = f.height * s[1];
				assertEquals(mode + " on " + s[0] + "x" + s[1], mode.aspect(), w / h, 0.001);
				assertTrue(f.width <= CaptureFrame.MAX_WIDTH_SHARE + 1e-9);
				assertTrue(f.height <= CaptureFrame.MAX_HEIGHT_SHARE + 1e-9);
				assertEquals(0.5, f.x + f.width / 2, 1e-9);
				assertEquals(0.5, f.y + f.height / 2, 1e-9);
			}
		}
	}

	@Test
	public void cropTakesExactlyTheFramedPart()
	{
		// a red frame-sized block in the middle of a blue screen
		BufferedImage screen = new BufferedImage(1600, 900, BufferedImage.TYPE_INT_RGB);
		Rectangle2D.Double frame = CaptureFrame.fractions(ArtMode.FOIL, 1600, 900);
		Rectangle px = CaptureFrame.toPixels(frame, 1600, 900);
		Graphics2D g = screen.createGraphics();
		g.setColor(Color.BLUE);
		g.fillRect(0, 0, 1600, 900);
		g.setColor(Color.RED);
		g.fillRect(px.x, px.y, px.width, px.height);
		g.dispose();

		BufferedImage art = ArtCaptureService.crop(screen, frame, ArtMode.FOIL, null);
		assertEquals(ArtMode.FOIL.aspect(), art.getWidth() / (double) art.getHeight(), 0.01);
		for (int[] p : new int[][] {{0, 0}, {art.getWidth() - 1, art.getHeight() - 1}, {art.getWidth() / 2, art.getHeight() / 2}})
		{
			assertEquals(Color.RED.getRGB(), art.getRGB(p[0], p[1]));
		}
	}

	@Test
	public void bigCapturesShrinkToTheMaximumAndSmallOnesKeepTheirSize()
	{
		assertArrayEquals(new int[] {1280, 720}, CaptureFrame.savedSize(ArtMode.MAIN, 1440));
		assertArrayEquals(new int[] {640, 360}, CaptureFrame.savedSize(ArtMode.MAIN, 360));
		assertArrayEquals(new int[] {1000, 1500}, CaptureFrame.savedSize(ArtMode.FOIL, 2100));
	}

	@Test
	public void aNarrowCaptureSitsMiddleOfAFullCardWithTheBackdropDownTheSides()
	{
		// a green screen; the frame is half the card's width
		BufferedImage screen = new BufferedImage(1600, 900, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = screen.createGraphics();
		g.setColor(Color.GREEN);
		g.fillRect(0, 0, 1600, 900);
		g.dispose();
		Rectangle2D.Double frame = CaptureFrame.toFractions(new Rectangle(500, 200, 320, 360), 1600, 900);
		BufferedImage backdrop = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
		Graphics2D b = backdrop.createGraphics();
		b.setColor(Color.MAGENTA);
		b.fillRect(0, 0, 8, 8);
		b.dispose();

		BufferedImage art = ArtCaptureService.crop(screen, frame, ArtMode.MAIN, backdrop);
		// full 16:9 card art at the capture's height
		assertEquals(640, art.getWidth());
		assertEquals(360, art.getHeight());
		assertEquals(Color.MAGENTA.getRGB(), art.getRGB(5, 180));
		assertEquals(Color.MAGENTA.getRGB(), art.getRGB(634, 180));
		assertEquals(Color.GREEN.getRGB(), art.getRGB(320, 180));
		assertEquals(Color.GREEN.getRGB(), art.getRGB(170, 10));
	}

	@Test
	public void submissionsGetSafeFileNamesAndReadableDetails()
	{
		ArtSubmission s = new ArtSubmission("Zenyte Legend!!", "Legendary", "Top of\nthe league", "Ray", ArtMode.FOIL,
			LocalDate.of(2026, 10, 5));
		assertEquals("zenyte-legend", s.slug());
		assertEquals("untitled-card", new ArtSubmission("  ?? ", null, null, null, ArtMode.MAIN, LocalDate.now()).slug());
		String details = s.detailsText();
		assertTrue(details.contains("Card name: Zenyte Legend!!"));
		assertTrue(details.contains("Flavor text: Top of the league"));
		assertTrue(details.contains("Art: Foil art (2:3)"));
		assertTrue(details.contains("Date: 2026-10-05"));
	}
}
