package com.cortcg.backend;

import lombok.Value;
import net.runelite.client.util.Text;

/**
 * Who a request to the CoR clan server is from. Sent as {@code reporter} on every POST. Built from values read
 * on the client thread.
 */
@Value
public class CorReporter
{
	/** RuneLite's account hash, as a string. Works like a password for the profile; only ever sent to the clan server. */
	String accountHash;
	/** the character's display name */
	String rsn;
	/** the name of the clan the character is in */
	String clan;

	/** The reporter for a logged-in character, or null while the account, name or clan is not known. */
	public static CorReporter of(long accountHash, String playerName, String clanName)
	{
		if (accountHash == -1L || isBlank(playerName) || isBlank(clanName))
		{
			return null;
		}
		return new CorReporter(Long.toString(accountHash), Text.sanitize(playerName).trim(),
			Text.sanitize(clanName).trim());
	}

	private static boolean isBlank(String value)
	{
		return value == null || value.trim().isEmpty();
	}
}
