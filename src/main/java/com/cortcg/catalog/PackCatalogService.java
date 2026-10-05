package com.cortcg.catalog;

import com.google.gson.Gson;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * The CoR booster packs for sale, loaded from {@value #RESOURCE} bundled with the plugin. Once the CoR clan
 * server sells packs, it will be fetched from there.
 */
@Slf4j
@Singleton
public class PackCatalogService
{
	static final String RESOURCE = "/com/cortcg/catalog/packs.json";

	/** The shape of {@value #RESOURCE}. */
	static final class PackFile
	{
		String version;
		int packSize;
		List<BoosterPackDefinition> packs;
	}

	private final Gson gson;
	private final AtomicReference<PackCatalogCache> cache =
		new AtomicReference<>(new PackCatalogCache("", 0, List.of(), false));
	private final AtomicReference<Runnable> changeListener = new AtomicReference<>();

	@Inject
	PackCatalogService(Gson gson)
	{
		this.gson = gson;
	}

	/** Registers a callback run whenever the pack list changes. */
	public void setChangeListener(Runnable listener)
	{
		changeListener.set(listener);
	}

	/** Loads the bundled pack list. */
	public void loadBundled()
	{
		cache.set(read(gson));
		Runnable listener = changeListener.get();
		if (listener != null)
		{
			listener.run();
		}
	}

	/** Current pack list; never null. */
	public PackCatalogCache getCache()
	{
		return cache.get();
	}

	/** Packs to show in the shop. */
	public List<BoosterPackDefinition> getVisibleBoosters()
	{
		return getCache().getPacks();
	}

	/** Finds a pack by collection key or id; null if not found. */
	public static BoosterPackDefinition findById(List<BoosterPackDefinition> packs, String packId)
	{
		if (packId == null || packId.isBlank() || packs == null)
		{
			return null;
		}
		for (BoosterPackDefinition pack : packs)
		{
			if (pack != null && (packId.equals(pack.getCollectionKey()) || packId.equals(pack.getId())))
			{
				return pack;
			}
		}
		return null;
	}

	static PackCatalogCache read(Gson gson)
	{
		try (InputStream in = PackCatalogService.class.getResourceAsStream(RESOURCE))
		{
			if (in == null)
			{
				log.warn("CoR TCG: {} is missing", RESOURCE);
				return new PackCatalogCache("", 0, List.of(), false);
			}
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				PackFile file = gson.fromJson(reader, PackFile.class);
				if (file == null)
				{
					return new PackCatalogCache("", 0, List.of(), false);
				}
				return new PackCatalogCache(file.version, file.packSize, file.packs, true);
			}
		}
		catch (Exception ex)
		{
			log.warn("CoR TCG: could not read {}", RESOURCE, ex);
			return new PackCatalogCache("", 0, List.of(), false);
		}
	}
}
