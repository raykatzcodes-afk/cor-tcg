package com.cortcg.catalog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class BundledCatalogTest
{
	private final Gson gson = new Gson();

	@Test
	public void bundledCardsLoadWithUniqueNamesAndKnownRarities()
	{
		List<CardDefinition> cards = CardCatalogService.read(gson);
		assertFalse(cards.isEmpty());
		Set<String> names = new HashSet<>();
		for (CardDefinition card : cards)
		{
			assertTrue("duplicate " + card.getName(), names.add(card.getName()));
			assertTrue(card.getName() + " rarity", RarityMath.tryParseTierLabel(card.getTierLabel()).isPresent());
		}
	}

	@Test
	public void everyBundledPackHasCardsToRoll()
	{
		PackCatalogCache packs = PackCatalogService.read(gson);
		assertFalse(packs.getPacks().isEmpty());
		assertTrue(packs.getPackSize() > 0);
		List<CardDefinition> cards = CardCatalogService.read(gson);
		for (BoosterPackDefinition pack : packs.getPacks())
		{
			assertTrue(pack.getPrice() > 0);
			assertTrue(pack.getId() + " has no cards",
				cards.stream().anyMatch(c -> BoosterPackDefinition.cardMatchesRegion(c, pack.getCategoryFilters())));
		}
		assertEquals(packs.getPacks().get(0), PackCatalogService.findById(packs.getPacks(), packs.getPacks().get(0).getId()));
	}
}
