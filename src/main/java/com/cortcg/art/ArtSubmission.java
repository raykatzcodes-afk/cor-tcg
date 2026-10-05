package com.cortcg.art;

import java.time.LocalDate;
import java.util.Locale;
import lombok.Value;

/** A player's card idea to go with captured art: what staff need to turn it into a card. */
@Value
public class ArtSubmission
{
	String cardName;
	/** the rarity the player suggests; staff decide */
	String suggestedRarity;
	String flavorText;
	String submittedBy;
	ArtMode mode;
	LocalDate date;

	/** Base of the saved file names, e.g. "zenyte-legend". */
	public String slug()
	{
		String s = cardName == null ? "" : cardName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
		s = s.replaceAll("^-+|-+$", "");
		return s.isEmpty() ? "untitled-card" : s;
	}

	/** The details file staff read alongside the art. */
	public String detailsText()
	{
		return "CoR TCG card art submission\n"
			+ "Card name: " + orDash(cardName) + "\n"
			+ "Suggested rarity: " + orDash(suggestedRarity) + "\n"
			+ "Flavor text: " + orDash(flavorText) + "\n"
			+ "Art: " + mode.label + "\n"
			+ "Submitted by: " + orDash(submittedBy) + "\n"
			+ "Date: " + date + "\n";
	}

	private static String orDash(String s)
	{
		return s == null || s.trim().isEmpty() ? "-" : s.trim().replace('\n', ' ');
	}
}
