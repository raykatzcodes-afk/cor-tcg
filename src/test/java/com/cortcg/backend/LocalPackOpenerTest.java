package com.cortcg.backend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.cortcg.catalog.CardDefinition;
import com.cortcg.catalog.RarityMath;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.Test;

public class LocalPackOpenerTest
{
	private static CardDefinition card(String name, String tier)
	{
		CardDefinition card = new CardDefinition();
		card.setName(name);
		card.setTierLabel(tier);
		return card;
	}

	@Test
	public void commonsAreCommonAndGodliesAreRare()
	{
		List<CardDefinition> pool = Arrays.asList(card("a", "Common"), card("b", "Rare"), card("c", "Godly"));
		Map<RarityMath.Tier, Integer> counts = new EnumMap<>(RarityMath.Tier.class);
		Random random = new Random(42);
		int rolls = 100_000;
		for (int i = 0; i < rolls; i++)
		{
			CardDefinition rolled = LocalPackOpener.roll(pool, random);
			counts.merge(RarityMath.tierFromLabel(rolled.getTierLabel()), 1, Integer::sum);
		}
		// weights 50 : 13 : 0.3 among the rarities this pool has
		double common = counts.get(RarityMath.Tier.COMMON) / (double) rolls;
		double godly = counts.getOrDefault(RarityMath.Tier.GODLY, 0) / (double) rolls;
		assertEquals(50 / 63.3, common, 0.01);
		assertEquals(0.3 / 63.3, godly, 0.002);
	}

	@Test
	public void aPoolOfOneRarityAlwaysRollsIt()
	{
		List<CardDefinition> pool = Arrays.asList(card("x", "Epic"), card("y", "Epic"));
		Random random = new Random(1);
		for (int i = 0; i < 100; i++)
		{
			assertTrue(pool.contains(LocalPackOpener.roll(pool, random)));
		}
	}
}
