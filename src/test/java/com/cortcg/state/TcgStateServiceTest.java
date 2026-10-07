package com.cortcg.state;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class TcgStateServiceTest
{
	private static OwnedCardInstance card(String id, String name)
	{
		return new OwnedCardInstance(id, name, false, "Lavasockz", 1790000000000L);
	}

	private static TcgState stateWith(long revision, long points, List<OwnedCardInstance> cards)
	{
		return TcgState.empty()
			.withCollection(CollectionState.copyOf(cards))
			.withEconomy(new EconomyState(points, 3), points)
			.withPackRevealOverlayScale(1.5d)
			.withCloudSyncMarkers(revision, "");
	}

	@Test
	public void aSaveTheServerNeverSyncedKeepsOnlyItsSettings()
	{
		TcgState loaded = TcgStateService.withoutUnsyncedProgress(
			stateWith(0, 5000, Arrays.asList(card("a", "Ruby Raider"))));

		assertEquals(0, loaded.getEconomyState().getCredits());
		assertEquals(0, loaded.getEconomyState().getOpenedPacks());
		assertEquals(0, loaded.getTotalCreditsGained());
		assertTrue(loaded.getCollectionState().getOwnedInstances().isEmpty());
		assertEquals(1.5d, loaded.getPackRevealOverlayScale(), 0.0001);
	}

	@Test
	public void theServersLastCopyIsKept()
	{
		TcgState loaded = TcgStateService.withoutUnsyncedProgress(
			stateWith(9, 1240, Arrays.asList(card("a", "Ruby Raider"))));

		assertEquals(1240, loaded.getEconomyState().getCredits());
		assertEquals(1, loaded.getCollectionState().getOwnedInstances().size());
	}

	@Test
	public void theServersStateReplacesWhatWasHeld()
	{
		TcgStateService service = new TcgStateService(stateWith(9, 1240, Arrays.asList(card("a", "Ruby Raider"))));

		service.replaceFromCloudState(CollectionState.copyOf(Arrays.asList(card("b", "Opal Recruit"))),
			new EconomyState(240, 5), 5240, 10, "", "", null);

		assertEquals(240, service.getCredits());
		assertEquals(5, service.getState().getEconomyState().getOpenedPacks());
		assertEquals(5240, service.getState().getTotalCreditsGained());
		assertEquals(10, service.getState().getCloudRevision());
		assertEquals(1, service.getState().getCollectionState().getOwnedInstances().size());
		assertEquals("Opal Recruit", service.getState().getCollectionState().getOwnedInstances().get(0).getCardName());
	}

	@Test
	public void aPulledCardAlreadyHeldIsNotCountedTwice()
	{
		TcgStateService service = new TcgStateService(stateWith(9, 1240, Arrays.asList(card("a", "Ruby Raider"))));

		service.addOwnedCardInstances(Arrays.asList(card("a", "Ruby Raider"), card("b", "Ruby Raider")));
		service.addOwnedCardInstances(Arrays.asList(card("b", "Ruby Raider")));

		assertEquals(2, service.getState().getCollectionState().getOwnedInstances().size());
		assertEquals(Integer.valueOf(2), service.getState().getCollectionState().getOwnedCards()
			.get(new CardCollectionKey("Ruby Raider", false)));
	}
}
