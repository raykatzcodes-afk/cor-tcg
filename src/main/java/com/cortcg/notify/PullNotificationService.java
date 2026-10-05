package com.cortcg.notify;

import com.cortcg.catalog.CardDatabase;
import com.cortcg.catalog.CardDefinition;
import com.cortcg.catalog.RarityMath;
import com.cortcg.pack.PackRevealService.RevealCard;
import com.cortcg.state.CardCollectionKey;
import com.cortcg.state.PackCardResult;
import com.cortcg.util.CardDisplayNames;
import com.cortcg.util.TcgPluginGameMessages;
import java.awt.Color;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.chat.ChatMessageManager;

/**
 * "You added X to your collection" lines in your own chat as cards are revealed. Only on this client: nothing
 * is sent anywhere. (OSRS TCG's party, Dink and webhook announcements are left out for now.)
 */
@Singleton
public class PullNotificationService
{
	private final ChatMessageManager chatMessageManager;
	private final CardDatabase cardDatabase;

	@Inject
	PullNotificationService(ChatMessageManager chatMessageManager, CardDatabase cardDatabase)
	{
		this.chatMessageManager = chatMessageManager;
		this.cardDatabase = cardDatabase;
	}

	/**
	 * Hook for announcing a single pull (party, Dink, webhooks in OSRS TCG); not used yet.
	 * @return whether the collection line for it was posted, so the reveal doesn't post it again
	 */
	public boolean notifyPull(String cardName, boolean newForCollection, boolean foil, RarityMath.Tier tier,
		String instanceId, Double condition)
	{
		return false;
	}

	/** Hook for announcing a whole pack at the end of its reveal; not used yet. */
	public void notifyPackAtEnd(List<RevealCard> cards)
	{
	}

	/** Chats a "you added" line for a revealed card. */
	public void postCollectionAddChat(RevealCard card)
	{
		if (card == null || card.getPull() == null)
		{
			return;
		}
		PackCardResult pull = card.getPull();
		if (pull.getCardName() == null || pull.getCardName().isBlank())
		{
			return;
		}
		String name = CardDisplayNames.titleForDefinition(card.getDefinition(), pull);
		if (name == null || name.isBlank() || "Card".equals(name))
		{
			name = CardDisplayNames.titleForPull(pull, card.getDefinition());
		}
		if (name == null || name.isBlank())
		{
			return;
		}
		Color rarity = card.getRarityColor() != null ? card.getRarityColor() : cardDatabase.chatRarityColorForCardName(name);
		post(name, card.isNew(), pull.isFoil(), rarity);
	}

	/** Chats a "you added" line for every pull of a pack opened without the reveal. */
	public void postAllCollectionAdds(List<PackCardResult> pulls, Set<CardCollectionKey> preOwnedCards)
	{
		if (pulls == null)
		{
			return;
		}
		Set<String> preOwned = new HashSet<>();
		if (preOwnedCards != null)
		{
			for (CardCollectionKey key : preOwnedCards)
			{
				if (key != null && key.getCardName() != null)
				{
					preOwned.add(ownedKey(key.getCardName(), key.isFoil()));
				}
			}
		}
		for (PackCardResult pull : pulls)
		{
			if (pull == null || pull.getCardName() == null || pull.getCardName().isBlank())
			{
				continue;
			}
			CardDefinition catalog = cardDatabase.findByName(pull.getCardName()).orElse(null);
			String name = CardDisplayNames.titleForPull(pull, catalog);
			post(name, !preOwned.contains(ownedKey(pull.getCardName(), pull.isFoil())), pull.isFoil(),
				cardDatabase.chatRarityColorForCardName(name));
		}
	}

	private void post(String cardName, boolean newForCollection, boolean foil, Color rarityColor)
	{
		TcgPluginGameMessages.queueFormattedGameMessage(chatMessageManager,
			TcgPluginGameMessages.formatYouAddedCollection(cardName, newForCollection, foil, rarityColor),
			TcgPluginGameMessages.plainYouAddedCollection(cardName, newForCollection, foil));
	}

	private static String ownedKey(String cardName, boolean foil)
	{
		return cardName.trim().toLowerCase(Locale.ROOT) + "|" + (foil ? "1" : "0");
	}
}
