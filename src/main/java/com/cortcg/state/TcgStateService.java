package com.cortcg.state;

import com.cortcg.persist.TcgSaveTrigger;
import com.cortcg.persist.TcgStateStore;
import com.cortcg.util.PackRevealZoomUtil;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Provider;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import com.cortcg.CorTcgConfig;
/**
 * Single owner of the live {@link TcgState} for the plugin session: exposes mutation methods that
 * replace the state and notify listeners, and delegates persistence to {@link TcgStateStore}.
 * All mutating methods are {@code synchronized}; the plain getter reads the volatile reference
 * without locking so any thread can observe the current snapshot cheaply. Points and cards belong
 * to the CoR clan server; what is held (and saved) here is the last snapshot it sent.
 */
@Singleton
@Slf4j
public class TcgStateService
{
	private final TcgStateStore stateStore;
	private final Provider<CorTcgConfig> config;
	private volatile TcgState state = TcgState.empty();
	private volatile CloudSidebarCollectionStats cloudCollectionStats;
	private volatile String cloudCollectionHash = "";
	private volatile String cloudGroupKey;
	private final TcgStateNotifier notifier = new TcgStateNotifier();

	@Inject
	public TcgStateService(
		TcgStateStore stateStore,
		Provider<CorTcgConfig> config)
	{
		this.stateStore = stateStore;
		this.config = config;
	}
/** Test/standalone constructor: no store, no notifications; starts from the given state (or {@code empty()}). */
	public TcgStateService(TcgState initialState)
	{
		this.stateStore = null;
		this.config = null;
		this.state = initialState == null ? TcgState.empty() : initialState;
	}
/**
	 * Loads state from {@link #stateStore}, replacing the in-memory state, then applies any pending
	 * schema-upgrade fixups. A save the clan server never synced keeps only its settings: its points
	 * and cards did not come from the server. No-op (keeps current in-memory state) if this service
	 * was constructed without a store.
	 */
	public synchronized void load()
	{
		if (stateStore == null)
		{
			return;
		}

		state = withoutUnsyncedProgress(stateStore.loadMaster().orElseGet(TcgState::empty));
		ensureProfileMetaSchemaFields();
	}
/** Drops the points and cards of a state that was never synced from the clan server (revision 0). */
	static TcgState withoutUnsyncedProgress(TcgState loaded)
	{
		if (loaded.getCloudRevision() > 0L)
		{
			return loaded;
		}
		return loaded
			.withCollection(CollectionState.empty())
			.withEconomy(EconomyState.empty(), 0L);
	}
/** Backfills {@code profileCreatedAtUnix} to now for profiles saved before that field existed. */
	private boolean ensureProfileMetaSchemaFields()
	{
		boolean changed = false;
		if (state.getProfileCreatedAtUnix() <= 0L)
		{
			state = state.withProfileCreatedAtUnix(TcgState.currentUnixSeconds());
			changed = true;
		}
		return changed;
	}
/** Stamps the profile-saved timestamp and delegates an incremental checkpoint save to the store. */
	public synchronized boolean saveCheckpoint(TcgSaveTrigger trigger)
	{
		if (stateStore == null)
		{
			return false;
		}
		state = state.withProfileSavedAtUnix(TcgState.currentUnixSeconds());
		return stateStore.saveCheckpoint(state, trigger == null ? TcgSaveTrigger.MANUAL : trigger);
	}
/** Stamps the profile-saved timestamp and delegates a full checkpoint save to the store. */
	public synchronized boolean saveFullCheckpoint(TcgSaveTrigger trigger)
	{
		if (stateStore == null)
		{
			return false;
		}
		state = state.withProfileSavedAtUnix(TcgState.currentUnixSeconds());
		return stateStore.saveFullCheckpoint(state, trigger == null ? TcgSaveTrigger.LOGOUT : trigger);
	}
/** Replaces live state with empty (after logout checkpoint). */
	public synchronized void clearInMemoryState()
	{
		state = TcgState.empty();
		cloudCollectionStats = null;
		cloudCollectionHash = "";
		cloudGroupKey = null;
		if (stateStore != null)
		{
			stateStore.clearLastKnownAccountHash();
		}
	}
/** Registers a listener invoked on any state change (economy, collection, ranks, etc). */
	public void addCollectionChangeListener(Runnable listener)
	{
		notifier.addStateChangeListener(listener);
	}
/** Unregisters a listener added via {@link #addCollectionChangeListener}. */
	public void removeCollectionChangeListener(Runnable listener)
	{
		notifier.removeStateChangeListener(listener);
	}
/** Registers a listener invoked specifically when the owned card collection is mutated. */
	public void addOwnedCollectionListener(Runnable listener)
	{
		notifier.addOwnedCollectionListener(listener);
	}
/** Unregisters a listener added via {@link #addOwnedCollectionListener}. */
	public void removeOwnedCollectionListener(Runnable listener)
	{
		notifier.removeOwnedCollectionListener(listener);
	}
/** Fires all general state-change listeners. */
	private void notifyStateChangeListeners()
	{
		notifier.notifyStateChangeListeners();
	}
/** Fires the collection-mutated notification path (general listeners plus owned-collection listeners). */
	private void notifyCollectionMutated()
	{
		notifier.notifyCollectionMutated();
	}
/** Returns the current state snapshot. */
	public TcgState getState()
	{
		return state;
	}
/** Sets the pack reveal overlay zoom, clamped to the valid range; a no-op if unchanged. */
	public synchronized void setPackRevealOverlayScale(double multiplier)
	{
		double clamped = PackRevealZoomUtil.clamp(multiplier);
		if (Double.compare(state.getPackRevealOverlayScale(), clamped) == 0)
		{
			return;
		}
		state = state.withPackRevealOverlayScale(clamped);
	}
/** Returns the points balance last sent by the clan server. */
	public long getCredits()
	{
		return state.getEconomyState().getCredits();
	}
/** Returns whether debug chat messages are enabled in config (false if no config is available). */
	public boolean isDebugChatEnabled()
	{
		return config != null && config.get().debugMessages();
	}
/**
	 * Applies a server-confirmed economy snapshot (credits, opened packs, lifetime total) without
	 * touching the collection, then notifies state-change listeners.
	 */
	public synchronized void replaceCloudEconomyCache(long credits, int openedPacks, long totalCreditsGained)
	{
		state = TcgCloudStateApplier.applyEconomy(state, credits, openedPacks, totalCreditsGained);
		log.debug("eco apply srv={}", credits);
		notifyStateChangeListeners();
	}
/**
	 * Replaces the full state (collection and economy) from a cloud sync response, updates the
	 * cached sidebar stats and collection hash, and notifies collection-mutated listeners.
	 */
	public synchronized void replaceFromCloudState(
		CollectionState collection,
		EconomyState economy,
		long totalCreditsGained,
		long cloudRevision,
		String cloudStateHash,
		String cloudCollectionHash,
		CloudSidebarCollectionStats sidebarStats)
	{
		EconomyState nextEconomy = economy == null ? EconomyState.empty() : economy;
		state = TcgCloudStateApplier.applyFull(
			state, collection, economy, totalCreditsGained, cloudRevision, cloudStateHash);
		if (sidebarStats != null)
		{
			this.cloudCollectionStats = sidebarStats;
		}
		this.cloudCollectionHash = cloudCollectionHash == null ? "" : cloudCollectionHash.trim();
		log.debug("state apply srv={} rev={}", nextEconomy.getCredits(), cloudRevision);
		notifyCollectionMutated();
	}
/** Updates the cloud revision/hash markers if they differ from the current ones (case-insensitive hash compare). */
	public synchronized void applyCloudSyncMarkers(long revision, String stateHash)
	{
		long nextRevision = Math.max(0L, revision);
		String nextHash = stateHash == null ? "" : stateHash.trim();
		if (state.getCloudRevision() == nextRevision
			&& state.getCloudStateHash().equalsIgnoreCase(nextHash))
		{
			return;
		}
		state = state.withCloudSyncMarkers(nextRevision, nextHash);
	}
/** Returns the current sidebar rank order, or null if unset. */
	public int[] getSidebarRanks()
	{
		return state.getSidebarRanks();
	}
/** Validates and replaces the sidebar ranks; a no-op if unchanged, otherwise notifies state-change listeners. */
	public synchronized void replaceSidebarRanks(int[] ranks)
	{
		int[] next = TcgState.copyRanks(ranks);
		int[] cur = state.getSidebarRanks();
		if (java.util.Arrays.equals(cur, next))
		{
			return;
		}
		state = state.withSidebarRanks(next);
		notifyStateChangeListeners();
	}
/** Replaces the cached cloud sidebar collection stats and notifies state-change listeners. */
	public synchronized void replaceCollectionStatsCache(CloudSidebarCollectionStats stats)
	{
		this.cloudCollectionStats = stats;
		notifyStateChangeListeners();
	}
/** Returns the cached cloud collection hash (never null). */
	public String getCloudCollectionHash()
	{
		String hash = cloudCollectionHash;
		return hash == null ? "" : hash;
	}
/** Returns the cached cloud sidebar collection stats, or null if none cached. */
	public CloudSidebarCollectionStats getCloudCollectionStats()
	{
		return cloudCollectionStats;
	}
/** Clears the cached cloud sidebar collection stats. */
	public synchronized void clearCollectionStatsCache()
	{
		this.cloudCollectionStats = null;
	}
/** Sets the cloud group key (trimmed; blank/null clears it); a no-op if unchanged, otherwise notifies owned-collection listeners. */
	public synchronized void replaceCloudGroupKey(String groupKey)
	{
		String next = groupKey == null || groupKey.isBlank() ? null : groupKey.trim();
		if (Objects.equals(cloudGroupKey, next))
		{
			return;
		}
		cloudGroupKey = next;
		notifier.notifyOwnedCollectionListeners();
	}
/** Returns the current cloud group key, or null if not in a cloud group. */
	public String getCloudGroupKey()
	{
		return cloudGroupKey;
	}
/** Clears the cloud group key. */
	public synchronized void clearCloudGroupKey()
	{
		replaceCloudGroupKey(null);
	}
/**
	 * Appends newly-pulled card instances to the collection and notifies collection-mutated listeners.
	 * Instances already held (by id) are skipped, so a pack the server already listed is not counted twice.
	 */
	public synchronized void addOwnedCardInstances(List<OwnedCardInstance> instances)
	{
		if (instances == null || instances.isEmpty())
		{
			return;
		}
		Set<String> held = new HashSet<>();
		for (OwnedCardInstance owned : state.getCollectionState().getOwnedInstances())
		{
			held.add(owned.getInstanceId());
		}
		List<OwnedCardInstance> fresh = new ArrayList<>();
		for (OwnedCardInstance instance : instances)
		{
			if (instance != null && held.add(instance.getInstanceId()))
			{
				fresh.add(instance);
			}
		}
		if (fresh.isEmpty())
		{
			return;
		}
		state = state.withCollection(state.getCollectionState().withInstancesAdded(fresh));
		notifyCollectionMutated();
	}
}
