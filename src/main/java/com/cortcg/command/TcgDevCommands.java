package com.cortcg.command;

import com.cortcg.state.TcgStateService;
import com.cortcg.ui.SidebarRefresh;
import com.cortcg.util.TcgPluginGameMessages;
import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import net.runelite.api.events.CommandExecuted;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;

/**
 * Commands for testing offline, only in RuneLite's developer mode: {@code ::tcgpoints <amount>} adds points so
 * packs can be opened before the CoR clan server hands them out.
 */
@Singleton
public class TcgDevCommands
{
	private final boolean developerMode;
	private final TcgStateService stateService;
	private final ClientThread clientThread;
	private final ChatMessageManager chatMessageManager;
	private final SidebarRefresh sidebarRefresh;

	@Inject
	TcgDevCommands(@Named("developerMode") boolean developerMode, TcgStateService stateService,
		ClientThread clientThread, ChatMessageManager chatMessageManager, SidebarRefresh sidebarRefresh)
	{
		this.developerMode = developerMode;
		this.stateService = stateService;
		this.clientThread = clientThread;
		this.chatMessageManager = chatMessageManager;
		this.sidebarRefresh = sidebarRefresh;
	}

	public void onCommandExecuted(CommandExecuted event)
	{
		if (!developerMode || event == null || !"tcgpoints".equalsIgnoreCase(event.getCommand()))
		{
			return;
		}
		long amount = parseAmount(event.getArguments());
		if (amount <= 0)
		{
			TcgPluginGameMessages.queueOnClientThread(clientThread, chatMessageManager, "Usage: ::tcgpoints <amount>");
			return;
		}
		stateService.replaceCloudEconomyCache(stateService.getAuthoritativeCredits() + amount,
			(int) stateService.getState().getEconomyState().getOpenedPacks(),
			stateService.getState().getTotalCreditsGained() + amount);
		SwingUtilities.invokeLater(sidebarRefresh::refresh);
		TcgPluginGameMessages.queueOnClientThread(clientThread, chatMessageManager,
			"Added " + amount + " points (now " + stateService.getCredits() + ").");
	}

	static long parseAmount(String[] args)
	{
		if (args == null || args.length == 0)
		{
			return 0;
		}
		try
		{
			return Long.parseLong(args[0].trim());
		}
		catch (NumberFormatException ex)
		{
			return 0;
		}
	}
}
