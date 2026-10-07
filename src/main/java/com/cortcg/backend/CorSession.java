package com.cortcg.backend;

import com.cortcg.CorTcgConfig;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;

/**
 * The player's link to their CoR profile on the clan server, where their points and cards live. Holds what
 * {@link CorSyncService} last found out; the setting, the login and the world type are checked live.
 */
@Singleton
public class CorSession
{
	/** shown when the clan server has banned or quarantined a profile */
	public static final String ACCOUNT_BANNED_STATUS = "Profile banned. Ask CoR staff.";
	public static final String ACCOUNT_QUARANTINED_STATUS = "Profile on hold. Ask CoR staff.";

	private final Client client;
	private final CorTcgConfig config;
	private final RestrictedWorldGuard restrictedWorldGuard;
	private volatile CorStatus serverStatus = CorStatus.WAITING;
	private volatile CorReporter reporter;

	@Inject
	CorSession(Client client, CorTcgConfig config, RestrictedWorldGuard restrictedWorldGuard)
	{
		this.client = client;
		this.config = config;
		this.restrictedWorldGuard = restrictedWorldGuard;
	}

	public CorStatus getStatus()
	{
		return CorStatus.resolve(isServerSyncEnabled(), !isRunescapeLoginRequired(), isRestrictedWorld(), serverStatus);
	}

	public CorConnectionState getConnectionState()
	{
		return getStatus().getConnectionState();
	}

	public String getStatusMessage()
	{
		return getStatus().getMessage();
	}

	/** The line to show across the sidebar, or null when there is nothing the player needs to do or know. */
	public String getSidebarNotice()
	{
		CorStatus status = getStatus();
		switch (status)
		{
			case CONNECTED:
			case WAITING:
			// these two replace the whole sidebar with their own notice
			case BANNED:
			case RESTRICTED_WORLD:
				return null;
			default:
				return status.getMessage();
		}
	}

	/** Whether the player turned on the setting that lets the plugin talk to the clan server. */
	public boolean isServerSyncEnabled()
	{
		return config.serverSync();
	}

	public boolean isRunescapeLoginRequired()
	{
		return client.getGameState() != GameState.LOGGED_IN || client.getAccountHash() == -1L;
	}

	/** Whether packs can be opened right now. */
	public boolean isSessionActive()
	{
		return getStatus() == CorStatus.CONNECTED && reporter != null;
	}

	/** Seasonal and other special worlds don't earn or spend points. */
	public boolean isRestrictedWorld()
	{
		return restrictedWorldGuard.isRestricted();
	}

	/** Until the player turns the setting on, nothing is sent to the clan server and no profile exists. */
	public boolean needsCloudConsent()
	{
		return !isServerSyncEnabled();
	}

	/** The server has one kind of lock ({@code 403 banned}: staff put the profile on hold), shown as "on hold". */
	public boolean isAccountBanned()
	{
		return false;
	}

	public boolean isAccountLocked()
	{
		return getStatus() == CorStatus.BANNED;
	}

	public boolean canOpenAccountPanel()
	{
		return false;
	}

	/** Who requests are sent as, read on the client thread by the last sync. Null until the name and clan are known. */
	public CorReporter getReporter()
	{
		return reporter;
	}

	void setReporter(CorReporter reporter)
	{
		this.reporter = reporter;
	}

	/** @return whether the status changed */
	boolean setServerStatus(CorStatus status)
	{
		CorStatus next = status == null ? CorStatus.WAITING : status;
		boolean changed = serverStatus != next;
		serverStatus = next;
		return changed;
	}
}
