package com.cortcg.backend;

import com.cortcg.catalog.BoosterPackDefinition;
import com.cortcg.state.CollectionState;
import com.cortcg.state.OwnedCardInstance;
import com.cortcg.state.PackCardResult;
import com.cortcg.state.PackOpenResult;
import com.cortcg.util.NumberFormatting;
import java.util.ArrayList;
import java.util.List;

/** Turns the CoR clan server's responses and errors into what the rest of the plugin already works with. */
public final class TcgServerMapper
{
	private TcgServerMapper()
	{
	}

	/** The collection in a state response. A card's {@code name} is what the collection is keyed by. */
	public static CollectionState toCollection(List<TcgStateResponse.Card> cards)
	{
		List<OwnedCardInstance> instances = new ArrayList<>();
		if (cards != null)
		{
			for (TcgStateResponse.Card card : cards)
			{
				if (card != null)
				{
					instances.add(new OwnedCardInstance(card.getInstanceId(), card.getName(), card.isFoil(),
						card.getPulledBy(), card.getPulledAt()));
				}
			}
		}
		return CollectionState.copyOf(instances);
	}

	/** The cards a pack open added to the collection. */
	public static List<OwnedCardInstance> toInstances(PackOpenResponse response)
	{
		List<OwnedCardInstance> instances = new ArrayList<>();
		if (response != null && response.getPulls() != null)
		{
			for (PackOpenResponse.Pull pull : response.getPulls())
			{
				if (pull != null)
				{
					instances.add(new OwnedCardInstance(pull.getInstanceId(), pull.getName(), pull.isFoil(),
						pull.getPulledBy(), pull.getPulledAt()));
				}
			}
		}
		return instances;
	}

	/**
	 * A pack open response as the result the reveal expects.
	 * @param booster the pack that was asked for; names the pack if the response does not
	 */
	public static PackOpenResult toPackOpenResult(PackOpenResponse response, BoosterPackDefinition booster)
	{
		List<PackCardResult> pulls = new ArrayList<>();
		if (response.getPulls() != null)
		{
			for (PackOpenResponse.Pull pull : response.getPulls())
			{
				if (pull == null)
				{
					continue;
				}
				pulls.add(new PackCardResult(pull.getName(), pull.isFoil(), pull.getInstanceId(), pull.getTierLabel(),
					pull.getScore(), pull.getImageUrl(), pull.getFoilImagePath(), pull.getArtistName(),
					pull.getArtistColor(), pull.getArtistUrl(), pull.getExamine(), pull.getCondition(),
					pull.getPulledBy(), pull.getPulledAt(), pull.getWikiPage(), pull.getDisplayName()));
			}
		}
		PackOpenResponse.Pack pack = response.getPack();
		String id = pack != null && !isBlank(pack.getId()) ? pack.getId() : booster == null ? null : booster.getId();
		String name = pack != null && !isBlank(pack.getName()) ? pack.getName() : booster == null ? null : booster.getName();
		return PackOpenResult.succeeded("Pack opened.", response.getPointsBefore(), response.getPointsAfter(),
			response.getPrice(), pulls, isBlank(name) ? id : name, id, false);
	}

	/**
	 * What to tell the player when a pack could not be opened.
	 * @param pointsHeld the balance the plugin last knew, used when the error does not carry one
	 * @param price the pack's catalog price, used when the error does not carry one
	 */
	public static String packOpenFailureMessage(Throwable failure, long pointsHeld, int price)
	{
		if (!(failure instanceof CorApiException))
		{
			return "Can't reach the CoR clan server. If the pack went through, your cards will show up shortly.";
		}
		CorApiException error = (CorApiException) failure;
		if (error.is(CorApiException.NOT_ENOUGH_POINTS))
		{
			long need = error.getPrice() == null ? price : error.getPrice();
			long have = error.getPoints() == null ? pointsHeld : error.getPoints();
			return "Not enough points (need " + NumberFormatting.format(need) + ", have "
				+ NumberFormatting.format(have) + ").";
		}
		if (error.is(CorApiException.UNKNOWN_PACK))
		{
			return "This pack is no longer sold. The shop will update shortly.";
		}
		if (error.is(CorApiException.EMPTY_PACK))
		{
			return "This pack has no cards yet.";
		}
		if (error.is(CorApiException.BANNED) || error.is(CorApiException.WRONG_CLAN)
			|| error.is(CorApiException.NAME_TAKEN))
		{
			return CorStatus.forFailure(error).getMessage();
		}
		if (error.getStatus() == 429)
		{
			return "You are opening packs too quickly. Try again in a minute.";
		}
		if (error.getStatus() >= 500)
		{
			return "The CoR clan server had a problem opening the pack. If it went through, your cards will show up shortly.";
		}
		return "The CoR clan server did not accept the pack request (HTTP " + error.getStatus() + ").";
	}

	private static boolean isBlank(String value)
	{
		return value == null || value.trim().isEmpty();
	}
}
