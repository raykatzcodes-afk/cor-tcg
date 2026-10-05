package com.cortcg;

import com.google.inject.Provides;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

/**
 * CoR TCG: collect the CoR clan's own trading cards. Points and packs belong to your CoR profile.
 * The card framework and interface are adapted from OSRS TCG by Az (see README).
 */
@Slf4j
@PluginDescriptor(
	name = "CoR TCG",
	description = "Collect the CoR clan's own trading cards",
	tags = {"tcg", "cards", "collection", "packs", "clan", "cor"}
)
public class CorTcgPlugin extends Plugin
{
	@Override
	protected void startUp()
	{
		log.debug("CoR TCG started");
	}

	@Override
	protected void shutDown()
	{
		log.debug("CoR TCG stopped");
	}

	@Provides
	CorTcgConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CorTcgConfig.class);
	}
}
