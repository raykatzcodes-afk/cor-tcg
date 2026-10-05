package com.cortcg;

import com.cortcg.config.CreditsPerHourWindow;
import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

/**
 * RuneLite config schema for CoR TCG. Each default method is a config item; the value shown to
 * the player is driven by the {@code name}/{@code description} on the {@link ConfigItem}
 * annotation, and the default method's return value is the out-of-the-box default.
 * In code, points are still called credits, as in OSRS TCG.
 */
@ConfigGroup(CorTcgConfig.GROUP)
public interface CorTcgConfig extends Config
{
	String GROUP = "cortcg";

	@ConfigSection(
		name = "General",
		description = "General settings.",
		position = 0
	)
	String generalSection = "general";

	@ConfigSection(
		name = "Points",
		description = "Points display.",
		position = 5
	)
	String creditsSection = "credits";

	/** Whether to show the on-screen points infobox. */
	@ConfigItem(
		keyName = "creditsInfobox",
		name = "Points infobox",
		description = "On-screen points.",
		section = creditsSection,
		position = 0
	)
	default boolean creditsInfobox()
	{
		return false;
	}

	/** Whether the points infobox also shows a points/hour rate. */
	@ConfigItem(
		keyName = "creditsPerHour",
		name = "Points per hour",
		description = "Points/h; Shift+RMB reset.",
		section = creditsSection,
		position = 1
	)
	default boolean creditsPerHour()
	{
		return true;
	}

	/** Sliding window used to compute the points/hour rate shown on the infobox. */
	@ConfigItem(
		keyName = "creditsPerHourWindow",
		name = "Points/h window",
		description = "Points/h window.",
		section = creditsSection,
		position = 2
	)
	default CreditsPerHourWindow creditsPerHourWindow()
	{
		return CreditsPerHourWindow.PERSISTENT;
	}

	@ConfigSection(
		name = "Pack opening",
		description = "Pack overlay and sounds.",
		position = 7
	)
	String packOpeningSection = "packOpening";

	/** Whether pack-opening sound effects play. */
	@ConfigItem(
		keyName = "enableSounds",
		name = "Enable pack opening sounds",
		description = "Play pack-opening sounds.",
		section = packOpeningSection,
		position = 0
	)
	default boolean enableSounds()
	{
		return true;
	}

	/** Whether condition/wear visual effects render on cards in the pack reveal overlay. */
	@ConfigItem(
		keyName = "showGradeWear",
		name = "Show grade wear",
		description = "Wear effects on pack-opening cards.",
		section = packOpeningSection,
		position = 1
	)
	default boolean showGradeWear()
	{
		return true;
	}

	/** Whether hovering an unflipped pack card highlights it by rarity. */
	@ConfigItem(
		keyName = "packRarityHighlight",
		name = "Rarity Highlight",
		description = "Rarity highlight on unflipped pack cards.",
		section = packOpeningSection,
		position = 2
	)
	default boolean packRarityHighlight()
	{
		return true;
	}

	/** Whether hovering an unflipped pack card shows its rarity name as text (accessibility aid alongside the highlight color). */
	@ConfigItem(
		keyName = "packRarityText",
		name = "Rarity Text",
		description = "Rarity name on hover for unflipped pack cards.",
		section = packOpeningSection,
		position = 3
	)
	default boolean packRarityText()
	{
		return false;
	}

	/** Color of the "[CoR TCG]" chat message prefix. */
	@ConfigItem(
		keyName = "chatPrefixColor",
		name = "Chat prefix colour",
		description = "Colour of the [CoR TCG] chat tag.",
		section = generalSection,
		position = 2
	)
	default Color chatPrefixColor()
	{
		return new Color(0xC4, 0x94, 0x1A);
	}

	@ConfigSection(
		name = "Debug",
		description = "Debug options.",
		position = 15
	)
	String debugSection = "debug";

	/** Whether verbose debug messages are printed to chat. */
	@ConfigItem(
		keyName = "debugMessages",
		name = "Debug messages",
		description = "Chat debug.",
		section = debugSection,
		position = 0
	)
	default boolean debugMessages()
	{
		return false;
	}
}
