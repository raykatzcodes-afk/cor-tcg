package com.cortcg.backend;

import com.cortcg.catalog.CardCatalogService;
import com.cortcg.catalog.PackCatalogService;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps the card and pack catalog in step with the CoR clan server. The catalog bundled with the plugin stays
 * until the first fetch works, and comes back when the player turns the server setting off.
 */
@Slf4j
@Singleton
public class CorCatalogSync
{
	static final long REFRESH_MS = 10 * 60_000L;
	/** how soon to ask again after a fetch failed */
	static final long RETRY_MS = 60_000L;

	private final CorApiClient api;
	private final CardCatalogService cardCatalogService;
	private final PackCatalogService packCatalogService;
	private String etag;
	/** version of the server catalog now loaded, or null while the bundled one is */
	private String loadedVersion;
	private long nextRefreshAtMs;
	private boolean inFlight;
	/** bumped when the bundled catalog is put back, so a fetch still in the air is ignored */
	private long generation;

	@Inject
	CorCatalogSync(CorApiClient api, CardCatalogService cardCatalogService, PackCatalogService packCatalogService)
	{
		this.api = api;
		this.cardCatalogService = cardCatalogService;
		this.packCatalogService = packCatalogService;
	}

	/** Fetches the catalog if it is time to. */
	public synchronized void refreshIfDue(long nowMs)
	{
		if (inFlight || nowMs < nextRefreshAtMs)
		{
			return;
		}
		inFlight = true;
		nextRefreshAtMs = nowMs + REFRESH_MS;
		long startedGeneration = generation;
		api.fetchCatalog(etag).whenComplete((fetch, failure) -> onFetched(startedGeneration, fetch, failure));
	}

	/** Makes the next {@link #refreshIfDue} fetch straight away, e.g. after the server did not know a pack. */
	public synchronized void refreshSoon()
	{
		nextRefreshAtMs = 0L;
	}

	/** Forgets the server's catalog, for when the plugin has just loaded the bundled one itself. */
	public synchronized void forget()
	{
		generation++;
		etag = null;
		loadedVersion = null;
		nextRefreshAtMs = 0L;
	}

	/** Puts the bundled catalog back and forgets the server's. */
	public synchronized void revertToBundled()
	{
		boolean serverCatalogLoaded = loadedVersion != null;
		forget();
		if (serverCatalogLoaded)
		{
			cardCatalogService.loadBundled();
			packCatalogService.loadBundled();
		}
	}

	private synchronized void onFetched(long startedGeneration, CorApiClient.CatalogFetch fetch, Throwable failure)
	{
		inFlight = false;
		if (startedGeneration != generation)
		{
			return;
		}
		if (failure != null || fetch == null)
		{
			log.debug("CoR TCG: catalog fetch failed", failure);
			nextRefreshAtMs = Math.min(nextRefreshAtMs, System.currentTimeMillis() + RETRY_MS);
			return;
		}
		if (fetch.isNotModified())
		{
			return;
		}
		TcgCatalogResponse catalog = fetch.getCatalog();
		if (catalog == null || catalog.getCards() == null || catalog.getPacks() == null)
		{
			log.debug("CoR TCG: catalog response had no cards or packs list, keeping the current catalog");
			return;
		}
		etag = fetch.getEtag();
		String version = catalog.getVersion() == null ? "" : catalog.getVersion();
		if (!version.isEmpty() && version.equals(loadedVersion))
		{
			return;
		}
		loadedVersion = version;
		cardCatalogService.applyServer(catalog.getCards(), version);
		packCatalogService.applyServer(version, catalog.getPackSize(), catalog.getPacks());
	}
}
