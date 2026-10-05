package com.cortcg.ui.art;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import com.cortcg.art.ArtMode;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class ArtSubmissionDialogTest
{
	@Test
	public void capturedArtRendersIntoBothCardLayouts()
	{
		BufferedImage art = new BufferedImage(160, 90, BufferedImage.TYPE_INT_RGB);
		for (ArtMode mode : ArtMode.values())
		{
			BufferedImage card = ArtSubmissionDialog.renderCard(art, mode, "Test", "Rare", "Flavor", 180, 260);
			assertEquals(180, card.getWidth());
			assertEquals(260, card.getHeight());
			// the card's middle shows something other than empty space
			assertNotEquals(0, card.getRGB(90, 100) >>> 24);
		}
	}

	@Test
	public void namesAndFlavorTextAreTidiedAndCapped()
	{
		assertEquals("Lava Lord", ArtSubmissionDialog.trimTo("  Lava \n Lord ", 40));
		assertEquals(5, ArtSubmissionDialog.trimTo("abcdefgh", 5).length());
		assertEquals("", ArtSubmissionDialog.trimTo(null, 5));
	}
}
