package com.cortcg.ui.welcome;

import com.cortcg.CorTcgConfig;
import java.awt.Color;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
/**
 * Hardcoded welcome-tab paragraphs (previously loaded from Welcome.json).
 */
@Singleton
public class WelcomeContent
{
	private static final Color DEFAULT_COLOR = new Color(0xBBBBBB);

	private static final List<WelcomeParagraph> PARAGRAPHS = List.of(
		new WelcomeParagraph("Welcome to CoR TCG", "#e8c458", 20, true),
		new WelcomeParagraph(
			"Say gz in the CoR clan chat to earn points, then spend them on booster packs and collect the cards. Gz's are counted by the CoR Clan plugin.",
			"#FFFFFF", 16, false),
		new WelcomeParagraph(
			"Your points and cards are kept on the CoR clan server. To use it, turn on \"" + CorTcgConfig.SERVER_SYNC_NAME + "\" in the CoR TCG settings.",
			"#FFFFFF", 16, false),
		new WelcomeParagraph(
			"Card scores are not meant to accurately reflect the in-game value, usefulness of the items or difficulty of the monster and boss encounters.",
			"#BBBBBB", 16, false),
		new WelcomeParagraph("Disclaimer", "#e8c458", 20, true),
		new WelcomeParagraph(
			"CoR TCG is a fan-made minigame for fun. Cards have no real-world or in-game value.\n\nDo not buy or sell cards for money, bonds, gold, or items. Trade at your own risk.",
			"#BBBBBB", 16, false)
	);

	@Inject
	public WelcomeContent()
	{
	}
/** @return the fixed list of welcome-tab paragraphs, in display order. */
	public List<WelcomeParagraph> getParagraphs()
	{
		return PARAGRAPHS;
	}
/**
	 * Resolves a paragraph's color string as hex (with or without a leading {@code #}),
	 * falling back to {@link #DEFAULT_COLOR} if blank or unparsable.
	 */
	public static Color resolveColor(String raw)
	{
		if (raw == null || raw.isBlank())
		{
			return DEFAULT_COLOR;
		}
		String t = raw.trim();
		try
		{
			String lower = t.toLowerCase();
			if (t.charAt(0) != '#' && !lower.startsWith("0x"))
			{
				t = "#" + t;
			}
			return Color.decode(t);
		}
		catch (NumberFormatException ex)
		{
			return DEFAULT_COLOR;
		}
	}
/** @return true only if {@code bold} is non-null and {@code true}. */
	public static boolean isBold(Boolean bold)
	{
		return Boolean.TRUE.equals(bold);
	}
/** @return point size to apply, or {@code <= 0} to keep the base font size */
	public static int resolveFontSize(Integer size)
	{
		return size == null ? 0 : size;
	}
}
