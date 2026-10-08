package com.cortcg.catalog;

import com.google.gson.Gson;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * The CoR cards. Starts from {@value #RESOURCE} bundled with the plugin, which is replaced by the CoR clan
 * server's card list once that has been fetched (see {@code CorCatalogSync}).
 */
@Slf4j
@Singleton
public class CardCatalogService
{
	static final String RESOURCE = "/com/cortcg/catalog/cards.json";

	/** The shape of {@value #RESOURCE}. */
	static final class CardFile
	{
		String version;
		List<CardDefinition> cards;
	}

	private final CardDatabase cardDatabase;
	private final Gson gson;
	private final AtomicReference<Runnable> changeListener = new AtomicReference<>();

	@Inject
	CardCatalogService(CardDatabase cardDatabase, Gson gson)
	{
		this.cardDatabase = cardDatabase;
		this.gson = gson;
	}

	/** Registers a callback run whenever the card list changes. */
	public void setChangeListener(Runnable listener)
	{
		changeListener.set(listener);
	}

	/** Loads the bundled card list into the {@link CardDatabase}. */
	public void loadBundled()
	{
		List<CardDefinition> cards = read(gson);
		cardDatabase.replaceCards(cards, "bundled " + RESOURCE);
		notifyChanged();
	}

	/** Loads the CoR clan server's card list into the {@link CardDatabase}. */
	public void applyServer(List<CardDefinition> cards, String version)
	{
		cardDatabase.replaceCards(cards, "CoR clan server catalog " + version);
		notifyChanged();
	}

	private void notifyChanged()
	{
		Runnable listener = changeListener.get();
		if (listener != null)
		{
			listener.run();
		}
	}

	public static List<CardDefinition> read(Gson gson)
	{
		try (InputStream in = CardCatalogService.class.getResourceAsStream(RESOURCE))
		{
			if (in == null)
			{
				log.warn("CoR TCG: {} is missing", RESOURCE);
				return Collections.emptyList();
			}
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				CardFile file = gson.fromJson(reader, CardFile.class);
				return file == null || file.cards == null ? Collections.emptyList() : file.cards;
			}
		}
		catch (Exception ex)
		{
			log.warn("CoR TCG: could not read {}", RESOURCE, ex);
			return Collections.emptyList();
		}
	}
}
