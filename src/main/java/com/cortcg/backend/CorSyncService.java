package com.cortcg.backend;

import com.cortcg.CorTcgConfig;
import com.cortcg.credit.CreditsRateTracker;
import com.cortcg.state.EconomyState;
import com.cortcg.state.TcgStateService;
import com.cortcg.ui.SidebarRefresh;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.inject.Provider;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.clan.ClanSettings;
import net.runelite.client.callback.ClientThread;

/**
 * Keeps the plugin in step with the CoR clan server while the server setting is on: fetches the player's
 * points and cards after login and then about once a minute, and keeps the catalog fresh. Nothing is sent
 * while the setting is off. The character's name and clan are read on the client thread; requests run on
 * OkHttp's threads.
 */
@Slf4j
@Singleton
public class CorSyncService
{
	private static final long HEARTBEAT_SECONDS = 5L;
	static final long STATE_INTERVAL_MS = 60_000L;
	/** how soon to ask again after a state fetch got no answer */
	static final long STATE_RETRY_MS = 15_000L;
	/** how long after login a missing clan still counts as "not loaded yet" */
	static final long CLAN_GRACE_MS = 15_000L;

	private final Client client;
	private final ClientThread clientThread;
	private final CorTcgConfig config;
	private final CorApiClient api;
	private final CorSession session;
	private final CorCatalogSync catalogSync;
	private final TcgStateService stateService;
	private final CreditsRateTracker creditsRateTracker;
	private final ScheduledExecutorService scheduler;
	private final Provider<SidebarRefresh> sidebarRefresh;

	private ScheduledFuture<?> heartbeat;
	private boolean wasEnabled;
	/** bumped whenever answers still in the air stop being wanted: logout, another character, a newer pack open */
	private long generation;
	/** revision of the state last applied for this character, or -1 */
	private long lastRevision = -1L;
	private long lastTotalEarned;
	private long nextStateSyncAtMs;
	private boolean stateInFlight;
	private long loggedInSinceMs;
	private CorReporter lastReporter;

	@Inject
	CorSyncService(Client client, ClientThread clientThread, CorTcgConfig config, CorApiClient api,
		CorSession session, CorCatalogSync catalogSync, TcgStateService stateService,
		CreditsRateTracker creditsRateTracker, ScheduledExecutorService scheduler,
		Provider<SidebarRefresh> sidebarRefresh)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.config = config;
		this.api = api;
		this.session = session;
		this.catalogSync = catalogSync;
		this.stateService = stateService;
		this.creditsRateTracker = creditsRateTracker;
		this.scheduler = scheduler;
		this.sidebarRefresh = sidebarRefresh;
	}

	/** Starts the sync loop. Called by the plugin on startup. */
	public synchronized void start()
	{
		api.start();
		catalogSync.forget();
		if (heartbeat == null)
		{
			heartbeat = scheduler.scheduleWithFixedDelay(this::heartbeat, 0L, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
		}
	}

	/** Stops the sync loop and ignores answers still on their way. Called by the plugin on shutdown. */
	public synchronized void stop()
	{
		if (heartbeat != null)
		{
			heartbeat.cancel(false);
			heartbeat = null;
		}
		api.stop();
		wasEnabled = false;
		resetProfile();
	}

	/** The server setting was switched: act on it now rather than at the next heartbeat. */
	public void onSettingChanged()
	{
		scheduler.execute(this::heartbeat);
		sidebarRefresh.get().refresh();
	}

	/** The player logged out: forget who they were. */
	public synchronized void onLoggedOut()
	{
		resetProfile();
	}

	/**
	 * Something about the player may have changed (logged in, clan loaded): look now rather than at the next
	 * heartbeat. Only fetches if a fetch is due, so it is fine to call often.
	 */
	public void poke()
	{
		clientThread.invokeLater(this::syncOnClientThread);
	}

	/** Fetches the player's points and cards now, whether or not a fetch is due (right after a pack open). */
	public void requestStateSync()
	{
		synchronized (this)
		{
			nextStateSyncAtMs = 0L;
		}
		poke();
	}

	/** Marks the point answers must be newer than to be applied; pass it back to {@link #applyPackOpen}. */
	public synchronized long generation()
	{
		return generation;
	}

	/**
	 * Applies an opened pack: the new balance and the pulled cards.
	 * @param startedGeneration {@link #generation()} from before the request was sent
	 * @return false if the player logged out or changed character meanwhile, and nothing was applied
	 */
	public synchronized boolean applyPackOpen(long startedGeneration, PackOpenResponse response)
	{
		if (startedGeneration != generation)
		{
			return false;
		}
		// a state fetch sent before this answer may be older than it
		generation++;
		if (response.getRevision() > lastRevision)
		{
			stateService.addOwnedCardInstances(TcgServerMapper.toInstances(response));
			stateService.replaceCloudEconomyCache(response.getPointsAfter(), (int) response.getOpenedPacks(),
				stateService.getState().getTotalCreditsGained());
			stateService.applyCloudSyncMarkers(response.getRevision(), "");
			lastRevision = response.getRevision();
		}
		setStatus(CorStatus.CONNECTED);
		return true;
	}

	/** A request other than the state fetch learned something about the profile, e.g. {@code 403 banned}. */
	public synchronized void reportFailure(Throwable failure)
	{
		CorStatus status = CorStatus.forFailure(failure);
		if (status != CorStatus.UNREACHABLE && status != CorStatus.RATE_LIMITED)
		{
			setStatus(status);
		}
	}

	private void heartbeat()
	{
		try
		{
			boolean enabled = config.serverSync();
			synchronized (this)
			{
				if (heartbeat == null)
				{
					return;
				}
				if (!enabled)
				{
					if (wasEnabled)
					{
						wasEnabled = false;
						resetProfile();
						catalogSync.revertToBundled();
						sidebarRefresh.get().refresh();
					}
					return;
				}
				wasEnabled = true;
			}
			catalogSync.refreshIfDue(System.currentTimeMillis());
			clientThread.invokeLater(this::syncOnClientThread);
		}
		catch (RuntimeException ex)
		{
			log.debug("CoR TCG: sync heartbeat failed", ex);
		}
	}

	/** Reads who the player is and fetches their state if it is time to. Runs on the client thread. */
	private void syncOnClientThread()
	{
		if (!config.serverSync() || client.getGameState() != GameState.LOGGED_IN || session.isRestrictedWorld())
		{
			return;
		}
		long accountHash = client.getAccountHash();
		Player player = client.getLocalPlayer();
		ClanSettings clan = client.getClanSettings();
		onPlayerRead(accountHash, player == null ? null : player.getName(), clan == null ? null : clan.getName(),
			System.currentTimeMillis());
	}

	private synchronized void onPlayerRead(long accountHash, String playerName, String clanName, long nowMs)
	{
		if (heartbeat == null || accountHash == -1L)
		{
			return;
		}
		if (loggedInSinceMs == 0L)
		{
			loggedInSinceMs = nowMs;
		}
		if (playerName == null || playerName.trim().isEmpty())
		{
			setStatus(CorStatus.WAITING);
			return;
		}
		CorReporter reporter = CorReporter.of(accountHash, playerName, clanName);
		if (reporter == null)
		{
			// the clan loads a moment after login, so only call it "no clan" once it has had time to
			lastReporter = null;
			session.setReporter(null);
			setStatus(nowMs - loggedInSinceMs < CLAN_GRACE_MS ? CorStatus.WAITING : CorStatus.NO_CLAN);
			return;
		}
		if (!reporter.equals(lastReporter))
		{
			generation++;
			lastRevision = -1L;
			lastTotalEarned = 0L;
			nextStateSyncAtMs = 0L;
			lastReporter = reporter;
			session.setReporter(reporter);
		}
		if (stateInFlight || nowMs < nextStateSyncAtMs)
		{
			return;
		}
		stateInFlight = true;
		nextStateSyncAtMs = nowMs + STATE_INTERVAL_MS;
		long startedGeneration = generation;
		api.fetchState(reporter).whenComplete((state, failure) -> onStateFetched(startedGeneration, state, failure));
	}

	private synchronized void onStateFetched(long startedGeneration, TcgStateResponse state, Throwable failure)
	{
		stateInFlight = false;
		if (startedGeneration != generation)
		{
			return;
		}
		if (failure != null || state == null)
		{
			log.debug("CoR TCG: state fetch failed", failure);
			if (CorApiException.isRetryable(failure))
			{
				nextStateSyncAtMs = Math.min(nextStateSyncAtMs, System.currentTimeMillis() + STATE_RETRY_MS);
			}
			setStatus(CorStatus.forFailure(failure));
			return;
		}
		if (state.getRevision() != lastRevision)
		{
			stateService.replaceFromCloudState(TcgServerMapper.toCollection(state.getCards()),
				new EconomyState(state.getPoints(), state.getOpenedPacks()), state.getTotalEarned(),
				state.getRevision(), "", "", null);
			if (lastRevision >= 0L && state.getTotalEarned() > lastTotalEarned)
			{
				creditsRateTracker.recordCreditGain(state.getTotalEarned() - lastTotalEarned);
			}
			lastRevision = state.getRevision();
			lastTotalEarned = state.getTotalEarned();
		}
		setStatus(CorStatus.CONNECTED);
	}

	private void resetProfile()
	{
		generation++;
		lastRevision = -1L;
		lastTotalEarned = 0L;
		nextStateSyncAtMs = 0L;
		loggedInSinceMs = 0L;
		lastReporter = null;
		session.setReporter(null);
		session.setServerStatus(CorStatus.WAITING);
	}

	private void setStatus(CorStatus status)
	{
		if (session.setServerStatus(status))
		{
			sidebarRefresh.get().refresh();
		}
	}
}
