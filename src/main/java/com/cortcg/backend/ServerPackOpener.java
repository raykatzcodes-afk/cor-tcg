package com.cortcg.backend;

import com.cortcg.catalog.BoosterPackDefinition;
import com.cortcg.state.PackOpenResult;
import com.cortcg.state.TcgStateService;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * Opens packs on the CoR clan server, which takes the points and rolls the cards, so a modified client can't
 * hand itself either. Never fails the future; failures come back as a failed {@link PackOpenResult} with a
 * message for the player.
 */
@Slf4j
@Singleton
public class ServerPackOpener
{
	private final CorApiClient api;
	private final CorSession session;
	private final CorSyncService syncService;
	private final CorCatalogSync catalogSync;
	private final TcgStateService stateService;

	@Inject
	ServerPackOpener(CorApiClient api, CorSession session, CorSyncService syncService, CorCatalogSync catalogSync,
		TcgStateService stateService)
	{
		this.api = api;
		this.session = session;
		this.syncService = syncService;
		this.catalogSync = catalogSync;
		this.stateService = stateService;
	}

	/**
	 * Asks the server to open the pack. Each purchase gets a fresh request id; the id is reused if the request
	 * has to be sent again, so the server returns the same pack instead of charging twice.
	 * @param beforeOpenRequest run just before the request is sent (arms the reveal's wait timer), or null
	 */
	public CompletableFuture<PackOpenResult> buyAndOpenPack(BoosterPackDefinition booster, Runnable beforeOpenRequest)
	{
		long pointsBefore = stateService.getCredits();
		if (booster == null || booster.getId() == null || booster.getId().trim().isEmpty())
		{
			return CompletableFuture.completedFuture(PackOpenResult.failed("No booster pack selected.", pointsBefore, 0));
		}
		int price = booster.getPrice();
		CorReporter reporter = session.getReporter();
		if (!session.isSessionActive() || reporter == null)
		{
			return CompletableFuture.completedFuture(
				PackOpenResult.failed(session.getStatusMessage(), pointsBefore, price));
		}
		long startedGeneration = syncService.generation();
		String requestId = UUID.randomUUID().toString();
		if (beforeOpenRequest != null)
		{
			beforeOpenRequest.run();
		}
		return api.openPack(reporter, booster.getId().trim(), requestId).handle((response, failure) ->
		{
			if (failure != null || response == null)
			{
				return onFailed(failure, pointsBefore, price);
			}
			if (!syncService.applyPackOpen(startedGeneration, response))
			{
				// logged out or switched character while the pack was opening; the next login shows it
				return PackOpenResult.failed("", pointsBefore, price);
			}
			syncService.requestStateSync();
			return TcgServerMapper.toPackOpenResult(response, booster);
		});
	}

	private PackOpenResult onFailed(Throwable failure, long pointsBefore, int price)
	{
		log.debug("CoR TCG: pack open failed", failure);
		syncService.reportFailure(failure);
		if (failure instanceof CorApiException && ((CorApiException) failure).is(CorApiException.UNKNOWN_PACK))
		{
			catalogSync.refreshSoon();
		}
		// the balance may have moved, and a request that got no answer may still have gone through
		syncService.requestStateSync();
		return PackOpenResult.failed(TcgServerMapper.packOpenFailureMessage(failure, pointsBefore, price),
			pointsBefore, price);
	}
}
