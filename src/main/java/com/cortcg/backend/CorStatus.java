package com.cortcg.backend;

import com.cortcg.CorTcgConfig;
import lombok.Getter;

/** Each situation the link to the CoR clan server can be in, with the line the sidebar shows for it. */
@Getter
public enum CorStatus
{
	SYNC_OFF(CorConnectionState.DISCONNECTED,
		"Not connected, so you can't earn or spend points. Turn on \"" + CorTcgConfig.SERVER_SYNC_NAME
			+ "\" in the CoR TCG settings."),
	LOGGED_OUT(CorConnectionState.DISCONNECTED, "Log in to see your points and open packs."),
	RESTRICTED_WORLD(CorConnectionState.DISCONNECTED, RestrictedWorldGuard.STATUS_MESSAGE),
	/** logged in, waiting for the character's name and clan to load or for the first answer */
	WAITING(CorConnectionState.CONNECTING, "Connecting to the CoR clan server..."),
	NO_CLAN(CorConnectionState.DISCONNECTED,
		"You are not in a clan. Join CoR to earn points and open packs."),
	WRONG_CLAN(CorConnectionState.ERROR, "Your clan is not CoR, so points and packs are not available."),
	NAME_TAKEN(CorConnectionState.ERROR,
		"Another account already uses this character name on the CoR clan server. Ask CoR staff to unlink it."),
	BANNED(CorConnectionState.ERROR, CorSession.ACCOUNT_QUARANTINED_STATUS),
	RATE_LIMITED(CorConnectionState.ERROR, "Too many requests to the CoR clan server, retrying shortly."),
	UNREACHABLE(CorConnectionState.ERROR, "Can't reach the CoR clan server, retrying shortly."),
	CONNECTED(CorConnectionState.CONNECTED, "Connected to the CoR clan server.");

	private final CorConnectionState connectionState;
	private final String message;

	CorStatus(CorConnectionState connectionState, String message)
	{
		this.connectionState = connectionState;
		this.message = message;
	}

	/**
	 * The status to show: the setting, the login and the world come first, then what the server last said.
	 * @param server what the last sync found; one of {@link #WAITING} and the values after it
	 */
	public static CorStatus resolve(boolean syncEnabled, boolean loggedIn, boolean restrictedWorld, CorStatus server)
	{
		if (!syncEnabled)
		{
			return SYNC_OFF;
		}
		if (!loggedIn)
		{
			return LOGGED_OUT;
		}
		if (restrictedWorld)
		{
			return RESTRICTED_WORLD;
		}
		return server == null ? WAITING : server;
	}

	/** What a failed request says about the link, e.g. {@code 403 wrong_clan}. */
	public static CorStatus forFailure(Throwable failure)
	{
		if (!(failure instanceof CorApiException))
		{
			return UNREACHABLE;
		}
		CorApiException error = (CorApiException) failure;
		if (error.is(CorApiException.BANNED))
		{
			return BANNED;
		}
		if (error.is(CorApiException.WRONG_CLAN))
		{
			return WRONG_CLAN;
		}
		if (error.is(CorApiException.NAME_TAKEN))
		{
			return NAME_TAKEN;
		}
		return error.getStatus() == 429 ? RATE_LIMITED : UNREACHABLE;
	}
}
