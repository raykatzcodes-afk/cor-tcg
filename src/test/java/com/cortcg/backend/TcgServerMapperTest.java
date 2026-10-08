package com.cortcg.backend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.cortcg.catalog.BoosterPackDefinition;
import com.cortcg.state.CardCollectionKey;
import com.cortcg.state.CollectionState;
import com.cortcg.state.OwnedCardInstance;
import com.cortcg.state.PackCardResult;
import com.cortcg.state.PackOpenResult;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import org.junit.Test;

public class TcgServerMapperTest
{
	private final Gson gson = new Gson();

	private static BoosterPackDefinition starterPack()
	{
		BoosterPackDefinition pack = new BoosterPackDefinition();
		pack.setId("cor-starter");
		pack.setName("Bundled name");
		pack.setPrice(1000);
		return pack;
	}

	@Test
	public void stateCardsBecomeACollectionKeyedByName()
	{
		TcgStateResponse state = gson.fromJson("{ \"cards\": ["
			+ "{ \"instanceId\": \"a\", \"cardId\": 12, \"name\": \"Ruby Raider\", \"foil\": false, \"pulledBy\": \"Lavasockz\", \"pulledAt\": 1790000000000 },"
			+ "{ \"instanceId\": \"b\", \"cardId\": 12, \"name\": \"Ruby Raider\", \"foil\": false },"
			+ "{ \"instanceId\": \"c\", \"cardId\": 12, \"name\": \"Ruby Raider\", \"foil\": true },"
			+ "{ \"instanceId\": \"d\", \"cardId\": 99, \"name\": null, \"foil\": false } ] }", TcgStateResponse.class);

		CollectionState collection = TcgServerMapper.toCollection(state.getCards());

		assertEquals(3, collection.getOwnedInstances().size());
		assertEquals(Integer.valueOf(2), collection.getOwnedCards().get(new CardCollectionKey("Ruby Raider", false)));
		assertEquals(Integer.valueOf(1), collection.getOwnedCards().get(new CardCollectionKey("Ruby Raider", true)));
		OwnedCardInstance first = collection.getOwnedInstances().get(0);
		assertEquals("a", first.getInstanceId());
		assertEquals("Lavasockz", first.getPulledByUsername());
		assertEquals(1790000000000L, first.getPulledAtEpochMs());
	}

	@Test
	public void aStateWithNoCardsIsAnEmptyCollection()
	{
		assertTrue(TcgServerMapper.toCollection(null).getOwnedInstances().isEmpty());
	}

	@Test
	public void packOpenBecomesTheResultTheRevealExpects()
	{
		PackOpenResponse response = gson.fromJson("{ \"pointsBefore\": 1240, \"pointsAfter\": 240, \"price\": 1000,"
			+ " \"openedPacks\": 5, \"revision\": 10, \"pack\": { \"id\": \"cor-starter\", \"name\": \"CoR Starter Pack\" },"
			+ " \"pulls\": [{ \"instanceId\": \"6f1c\", \"cardId\": 12, \"name\": \"Ruby Raider\", \"displayName\": null,"
			+ " \"foil\": true, \"tierLabel\": \"Uncommon\", \"score\": 60, \"imageUrl\": \"/tcg/art/5c1d9e0f2a3b4c6d\","
			+ " \"foilImagePath\": null, \"artistName\": \"CoR art team\", \"artistColor\": null, \"artistUrl\": null,"
			+ " \"examine\": \"Placeholder card.\", \"condition\": 0.83, \"pulledBy\": \"Lavasockz\","
			+ " \"pulledAt\": 1790000000000, \"wikiPage\": null }] }", PackOpenResponse.class);

		PackOpenResult result = TcgServerMapper.toPackOpenResult(response, starterPack());

		assertTrue(result.isSuccess());
		assertEquals(1240, result.getCreditsBefore());
		assertEquals(240, result.getCreditsAfter());
		assertEquals(1000, result.getPackPrice());
		assertEquals("cor-starter", result.getBoosterPackId());
		assertEquals("CoR Starter Pack", result.getBoosterDisplayName());
		assertFalse(result.isApexPack());
		assertEquals(1, result.getPulls().size());
		PackCardResult pull = result.getPulls().get(0);
		assertEquals("Ruby Raider", pull.getCardName());
		assertNull(pull.getDisplayName());
		assertTrue(pull.isFoil());
		assertEquals("6f1c", pull.getInstanceId());
		assertEquals("Uncommon", pull.getTierLabel());
		assertEquals(60, pull.getScore());
		assertEquals("/tcg/art/5c1d9e0f2a3b4c6d", pull.getImagePath());
		assertEquals("CoR art team", pull.getArtistName());
		assertEquals("Placeholder card.", pull.getExamine());
		assertEquals(0.83, pull.getCondition(), 0.0001);
		assertEquals("Lavasockz", pull.getPulledBy());
		assertEquals(Long.valueOf(1790000000000L), pull.getPulledAtEpochMs());

		List<OwnedCardInstance> instances = TcgServerMapper.toInstances(response);
		assertEquals(1, instances.size());
		assertEquals("6f1c", instances.get(0).getInstanceId());
		assertEquals("Ruby Raider", instances.get(0).getCardName());
		assertTrue(instances.get(0).isFoil());
	}

	@Test
	public void aResponseWithoutAPackIsNamedAfterThePackAskedFor()
	{
		PackOpenResult result = TcgServerMapper.toPackOpenResult(new PackOpenResponse(), starterPack());

		assertEquals("cor-starter", result.getBoosterPackId());
		assertEquals("Bundled name", result.getBoosterDisplayName());
		assertTrue(result.getPulls().isEmpty());
	}

	@Test
	public void eachServerErrorHasItsOwnMessage()
	{
		assertEquals("Not enough points (need 1 000, have 240).", TcgServerMapper.packOpenFailureMessage(
			new CorApiException(402, CorApiException.NOT_ENOUGH_POINTS, 240L, 1000L), 5, 5));
		assertEquals("Not enough points (need 750, have 100).", TcgServerMapper.packOpenFailureMessage(
			new CorApiException(402, CorApiException.NOT_ENOUGH_POINTS, null, null), 100, 750));
		assertEquals("This pack is no longer sold. The shop will update shortly.", TcgServerMapper.packOpenFailureMessage(
			new CorApiException(404, CorApiException.UNKNOWN_PACK, null, null), 0, 0));
		assertEquals("This pack has no cards yet.", TcgServerMapper.packOpenFailureMessage(
			new CorApiException(409, CorApiException.EMPTY_PACK, null, null), 0, 0));
		assertEquals(CorSession.ACCOUNT_QUARANTINED_STATUS, TcgServerMapper.packOpenFailureMessage(
			new CorApiException(403, CorApiException.BANNED, null, null), 0, 0));
		assertEquals(CorStatus.WRONG_CLAN.getMessage(), TcgServerMapper.packOpenFailureMessage(
			new CorApiException(403, CorApiException.WRONG_CLAN, null, null), 0, 0));
		assertEquals(CorStatus.NAME_TAKEN.getMessage(), TcgServerMapper.packOpenFailureMessage(
			new CorApiException(409, CorApiException.NAME_TAKEN, null, null), 0, 0));
		assertTrue(TcgServerMapper.packOpenFailureMessage(new CorApiException(429, "", null, null), 0, 0)
			.contains("too quickly"));
		assertTrue(TcgServerMapper.packOpenFailureMessage(new CorApiException(400, "invalid_body", null, null), 0, 0)
			.contains("HTTP 400"));
	}

	@Test
	public void noAnswerSaysThePackMayStillHaveGoneThrough()
	{
		String timedOut = TcgServerMapper.packOpenFailureMessage(new IOException("timeout"), 0, 0);
		String serverError = TcgServerMapper.packOpenFailureMessage(new CorApiException(500, "", null, null), 0, 0);

		assertTrue(timedOut.contains("Can't reach the CoR clan server"));
		assertTrue(timedOut.contains("will show up shortly"));
		assertTrue(serverError.contains("will show up shortly"));
	}
}
