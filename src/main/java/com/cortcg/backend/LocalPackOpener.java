package com.cortcg.backend;

import com.cortcg.catalog.BoosterPackDefinition;
import com.cortcg.catalog.CardDatabase;
import com.cortcg.catalog.CardDefinition;
import com.cortcg.catalog.PackCatalogService;
import com.cortcg.catalog.RarityMath;
import com.cortcg.state.OwnedCardInstance;
import com.cortcg.state.PackCardResult;
import com.cortcg.state.PackOpenResult;
import com.cortcg.state.TcgStateService;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.client.util.Text;

/**
 * Opens packs on this computer while the CoR clan server has no TCG endpoints yet: spends the pack's price in
 * points and rolls its cards here. Once the server opens packs, it replaces this, so a modified client can't
 * hand itself cards. Never throws; failures come back as a failed {@link PackOpenResult}.
 */
@Slf4j
@Singleton
public class LocalPackOpener
{
	/** Chance of each rarity per card, out of the total; rarer tiers missing from a pack are skipped. */
	static final Map<RarityMath.Tier, Double> TIER_WEIGHTS = new EnumMap<>(RarityMath.Tier.class);
	/** Chance of a card being foil. */
	static final double FOIL_CHANCE = 0.05;

	static
	{
		TIER_WEIGHTS.put(RarityMath.Tier.COMMON, 50.0);
		TIER_WEIGHTS.put(RarityMath.Tier.UNCOMMON, 25.0);
		TIER_WEIGHTS.put(RarityMath.Tier.RARE, 13.0);
		TIER_WEIGHTS.put(RarityMath.Tier.EPIC, 7.0);
		TIER_WEIGHTS.put(RarityMath.Tier.LEGENDARY, 3.5);
		TIER_WEIGHTS.put(RarityMath.Tier.MYTHIC, 1.2);
		TIER_WEIGHTS.put(RarityMath.Tier.GODLY, 0.3);
	}

	private final TcgStateService stateService;
	private final PackCatalogService packCatalog;
	private final CardDatabase cardDatabase;
	private final CorSession session;
	private final Client client;
	private final Random random = new Random();

	@Inject
	LocalPackOpener(TcgStateService stateService, PackCatalogService packCatalog, CardDatabase cardDatabase,
		CorSession session, Client client)
	{
		this.stateService = stateService;
		this.packCatalog = packCatalog;
		this.cardDatabase = cardDatabase;
		this.session = session;
		this.client = client;
	}

	/**
	 * Spends the pack's price and rolls its cards.
	 * @param beforeOpenRequest run just before the cards are rolled (arms the reveal's wait timer), or null
	 */
	public synchronized PackOpenResult buyAndOpenPack(BoosterPackDefinition booster, Runnable beforeOpenRequest)
	{
		long creditsBefore = stateService.getCredits();
		if (booster == null)
		{
			return PackOpenResult.failed("No booster pack selected.", creditsBefore, 0);
		}
		if (!session.isSessionActive())
		{
			return PackOpenResult.failed(session.getStatusMessage(), creditsBefore, booster.getPrice());
		}
		int price = booster.getPrice();
		if (creditsBefore < price)
		{
			return PackOpenResult.failed("Not enough points (need " + price + ", have " + creditsBefore + ").",
				creditsBefore, price);
		}
		List<CardDefinition> pool = new ArrayList<>();
		for (CardDefinition card : cardDatabase.getCards())
		{
			if (BoosterPackDefinition.cardMatchesRegion(card, booster.getCategoryFilters()))
			{
				pool.add(card);
			}
		}
		if (pool.isEmpty())
		{
			return PackOpenResult.failed("This pack has no cards yet.", creditsBefore, price);
		}
		if (beforeOpenRequest != null)
		{
			beforeOpenRequest.run();
		}

		String pulledBy = client.getLocalPlayer() == null || client.getLocalPlayer().getName() == null
			? ""
			: Text.sanitize(client.getLocalPlayer().getName());
		long now = System.currentTimeMillis();
		int cardsPerPack = Math.max(1, packCatalog.getCache().getPackSize());
		List<PackCardResult> pulls = new ArrayList<>();
		List<OwnedCardInstance> instances = new ArrayList<>();
		for (int i = 0; i < cardsPerPack; i++)
		{
			CardDefinition card = roll(pool, random);
			boolean foil = random.nextDouble() < FOIL_CHANCE;
			String instanceId = UUID.randomUUID().toString();
			PackCardResult pull = new PackCardResult(card.getName(), foil, instanceId, card.getTierLabel(),
				card.displayScore(foil), card.getImageUrl(), card.getFoilImagePath(), card.getArtistName(),
				card.getArtistColor(), card.getArtistUrl(), card.getExamine(), 0.6 + 0.4 * random.nextDouble(),
				pulledBy, now, card.getWikiPage(), card.getDisplayName());
			pulls.add(pull);
			instances.add(new OwnedCardInstance(instanceId, card.getName(), foil, pulledBy, now));
		}

		long creditsAfter = creditsBefore - price;
		stateService.addOwnedCardInstances(instances);
		stateService.replaceCloudEconomyCache(creditsAfter,
			(int) stateService.getState().getEconomyState().getOpenedPacks() + 1,
			stateService.getState().getTotalCreditsGained());
		String name = booster.getName() == null ? booster.getId() : booster.getName();
		return PackOpenResult.succeeded("Pack opened.", creditsBefore, creditsAfter, price, pulls, name,
			booster.getId(), false);
	}

	/** A card from {@code pool}: first a rarity by {@link #TIER_WEIGHTS} (only rarities in the pool), then a card of it. */
	static CardDefinition roll(List<CardDefinition> pool, Random random)
	{
		Map<RarityMath.Tier, List<CardDefinition>> byTier = new EnumMap<>(RarityMath.Tier.class);
		for (CardDefinition card : pool)
		{
			byTier.computeIfAbsent(RarityMath.tierFromLabel(card.getTierLabel()), t -> new ArrayList<>()).add(card);
		}
		double total = 0;
		for (RarityMath.Tier tier : byTier.keySet())
		{
			total += TIER_WEIGHTS.get(tier);
		}
		double pick = random.nextDouble() * total;
		for (Map.Entry<RarityMath.Tier, List<CardDefinition>> entry : byTier.entrySet())
		{
			pick -= TIER_WEIGHTS.get(entry.getKey());
			if (pick < 0)
			{
				List<CardDefinition> cards = entry.getValue();
				return cards.get(random.nextInt(cards.size()));
			}
		}
		// rounding left a sliver past the last tier
		List<CardDefinition> last = byTier.get(byTier.keySet().stream().reduce((a, b) -> b).orElseThrow());
		return last.get(random.nextInt(last.size()));
	}
}
