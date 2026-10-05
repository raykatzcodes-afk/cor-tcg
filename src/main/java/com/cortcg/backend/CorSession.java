package com.cortcg.backend;

import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;

/**
 * The player's link to their CoR profile, where their points and cards live. Until the CoR clan server
 * has TCG endpoints this runs offline: points and cards are kept on this computer ({@link LocalPackOpener}).
 */
@Singleton
public class CorSession
{
	/** shown when the clan server has banned or quarantined a profile */
	public static final String ACCOUNT_BANNED_STATUS = "Profile banned. Ask CoR staff.";
	public static final String ACCOUNT_QUARANTINED_STATUS = "Profile on hold. Ask CoR staff.";

	private final Client client;
	private final RestrictedWorldGuard restrictedWorldGuard;

	@Inject
	CorSession(Client client, RestrictedWorldGuard restrictedWorldGuard)
	{
		this.client = client;
		this.restrictedWorldGuard = restrictedWorldGuard;
	}

	public CorConnectionState getConnectionState()
	{
		return CorConnectionState.DISCONNECTED;
	}

	public String getStatusMessage()
	{
		return isRunescapeLoginRequired() ? "Log in to open packs" : "Offline mode: cards are kept on this computer";
	}

	public boolean isRunescapeLoginRequired()
	{
		return client.getGameState() != GameState.LOGGED_IN || client.getAccountHash() == -1L;
	}

	/** Whether packs can be opened right now. */
	public boolean isSessionActive()
	{
		return !isRunescapeLoginRequired() && !isRestrictedWorld();
	}

	/** Seasonal and other special worlds don't earn or spend points. */
	public boolean isRestrictedWorld()
	{
		return restrictedWorldGuard.isRestricted();
	}

	/** Offline mode has no profile to create, so there is nothing to consent to yet. */
	public boolean needsCloudConsent()
	{
		return false;
	}

	public boolean isAccountBanned()
	{
		return false;
	}

	public boolean isAccountLocked()
	{
		return false;
	}

	public boolean canOpenAccountPanel()
	{
		return false;
	}
}
