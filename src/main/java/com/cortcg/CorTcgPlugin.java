package com.cortcg;

import com.cortcg.art.ArtCaptureOverlay;
import com.cortcg.art.ArtCaptureService;
import com.cortcg.art.ArtFrameMouseListener;
import com.cortcg.art.ArtSubmissionStore;
import com.cortcg.backend.CorSyncService;
import com.cortcg.catalog.CardCatalogService;
import com.cortcg.catalog.CardDatabase;
import com.cortcg.catalog.PackCatalogService;
import com.cortcg.credit.CreditsRateTracker;
import com.cortcg.overlay.CreditsInfoboxMenuHandler;
import com.cortcg.overlay.CreditsInfoboxOverlay;
import com.cortcg.overlay.PackRevealInputListener;
import com.cortcg.overlay.PackRevealOverlay;
import com.cortcg.pack.PackRevealService;
import com.cortcg.pack.PackRevealSoundService;
import com.cortcg.persist.TcgSaveTrigger;
import com.cortcg.state.TcgStateService;
import com.cortcg.ui.TcgPanel;
import com.cortcg.util.TcgPluginGameMessages;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.clan.ClanID;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

/**
 * CoR TCG: collect the CoR clan's own trading cards. Wires up the sidebar panel, the pack-opening overlay and
 * the card and pack catalogs. Points, cards and pack opening belong to your CoR profile on the clan server
 * (opt-in, see {@link CorTcgConfig#serverSync()}); this computer only keeps the last copy the server sent.
 * <p>
 * The card framework and interface are adapted from OSRS TCG by Az (see README).
 */
@Slf4j
@PluginDescriptor(
	name = "CoR TCG",
	internalName = "cor-tcg",
	description = "Collect the CoR clan's own trading cards",
	tags = {"tcg", "cards", "collection", "packs", "clan", "cor"}
)
public class CorTcgPlugin extends Plugin
{
	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ChatMessageManager chatMessageManager;
	@Inject
	private CorTcgConfig config;
	@Inject
	private TcgStateService stateService;
	@Inject
	private CardDatabase cardDatabase;
	@Inject
	private CardCatalogService cardCatalogService;
	@Inject
	private PackCatalogService packCatalogService;
	@Inject
	private PackRevealService packRevealService;
	@Inject
	private PackRevealSoundService packRevealSoundService;
	@Inject
	private PackRevealOverlay packRevealOverlay;
	@Inject
	private PackRevealInputListener packRevealInputListener;
	@Inject
	private CreditsInfoboxOverlay creditsInfoboxOverlay;
	@Inject
	private CreditsInfoboxMenuHandler creditsInfoboxMenuHandler;
	@Inject
	private CreditsRateTracker creditsRateTracker;
	@Inject
	private CorSyncService syncService;
	@Inject
	private ArtCaptureService artCaptureService;
	@Inject
	private ArtCaptureOverlay artCaptureOverlay;
	@Inject
	private ArtFrameMouseListener artFrameMouseListener;
	@Inject
	private ArtSubmissionStore artSubmissionStore;
	@Inject
	private TcgPanel tcgPanel;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private MouseManager mouseManager;
	@Inject
	private KeyManager keyManager;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private EventBus eventBus;

	private NavigationButton navigationButton;
	/** account whose collection is loaded, or -1 */
	private long loadedAccountHash = -1L;

	@Override
	protected void startUp()
	{
		cardCatalogService.loadBundled();
		packCatalogService.loadBundled();
		try
		{
			artSubmissionStore.setPluginDirectory(getPluginDirectory());
		}
		catch (IOException ex)
		{
			log.warn("CoR TCG: no plugin data folder; card art can't be saved", ex);
		}
		if (client.getAccountHash() != -1L)
		{
			loadStateIfLoggedIn();
		}
		log.debug("CoR TCG started: {} cards, {} packs", cardDatabase.size(), packCatalogService.getVisibleBoosters().size());

		navigationButton = NavigationButton.builder()
			.tooltip("CoR TCG")
			.icon(buildPanelIcon())
			.priority(6)
			.panel(tcgPanel)
			.build();
		clientToolbar.addNavigation(navigationButton);
		overlayManager.add(packRevealOverlay);
		overlayManager.add(creditsInfoboxOverlay);
		overlayManager.add(artCaptureOverlay);
		mouseManager.registerMouseListener(packRevealInputListener);
		mouseManager.registerMouseWheelListener(packRevealInputListener);
		keyManager.registerKeyListener(packRevealInputListener);
		mouseManager.registerMouseListener(artFrameMouseListener);
		eventBus.register(creditsRateTracker);
		packCatalogService.setChangeListener(this::refreshPanelOnEdt);
		cardCatalogService.setChangeListener(this::refreshPanelOnEdt);
		tcgPanel.start();
		tcgPanel.refresh();
		TcgPluginGameMessages.setPrefixColor(config.chatPrefixColor());
		syncService.start();
	}

	@Override
	protected void shutDown()
	{
		syncService.stop();
		if (!stateService.saveFullCheckpoint(TcgSaveTrigger.PLUGIN_UNLOAD))
		{
			log.warn("CoR TCG failed to save your collection on plugin unload");
		}
		if (navigationButton != null)
		{
			clientToolbar.removeNavigation(navigationButton);
			navigationButton = null;
		}
		eventBus.unregister(creditsRateTracker);
		overlayManager.remove(packRevealOverlay);
		overlayManager.remove(creditsInfoboxOverlay);
		overlayManager.remove(artCaptureOverlay);
		artCaptureService.cancel();
		mouseManager.unregisterMouseListener(packRevealInputListener);
		mouseManager.unregisterMouseWheelListener(packRevealInputListener);
		keyManager.unregisterKeyListener(packRevealInputListener);
		mouseManager.unregisterMouseListener(artFrameMouseListener);
		packRevealSoundService.hardStop();
		packRevealService.reset();
		packCatalogService.setChangeListener(null);
		cardCatalogService.setChangeListener(null);
		tcgPanel.stop();
		loadedAccountHash = -1L;
	}

	/** Gives up on a pack reveal still waiting for its cards after the timeout. */
	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!packRevealService.isAwaitingServerPulls())
		{
			return;
		}
		packRevealService.tick();
		if (packRevealService.consumePendingPullsTimeout())
		{
			TcgPluginGameMessages.queueOnClientThread(clientThread, chatMessageManager,
				PackRevealService.PENDING_PULLS_TIMEOUT_MESSAGE);
			tcgPanel.clearPackRevealSidebarFreeze();
			SwingUtilities.invokeLater(tcgPanel::refreshAfterPackRevealClose);
		}
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown event)
	{
		stateService.saveFullCheckpoint(TcgSaveTrigger.CLIENT_SHUTDOWN);
	}

	/** Loads the account's collection on login; saves it on logout. */
	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState gs = event.getGameState();
		if (gs == GameState.LOGIN_SCREEN)
		{
			artCaptureService.cancel();
			stateService.saveFullCheckpoint(TcgSaveTrigger.LOGOUT);
			stateService.clearInMemoryState();
			loadedAccountHash = -1L;
			syncService.onLoggedOut();
		}
		else if (gs == GameState.LOGGED_IN)
		{
			loadStateIfLoggedIn();
			syncService.poke();
		}
		tcgPanel.refresh();
	}

	/** The clan loads a moment after login; the server needs its name before it will answer. */
	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		if (event.getClanId() == ClanID.CLAN)
		{
			syncService.poke();
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		loadedAccountHash = -1L;
		loadStateIfLoggedIn();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!CorTcgConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		if ("chatPrefixColor".equals(event.getKey()))
		{
			TcgPluginGameMessages.setPrefixColor(config.chatPrefixColor());
		}
		else if (CorTcgConfig.SERVER_SYNC_KEY.equals(event.getKey()))
		{
			syncService.onSettingChanged();
		}
	}

	@Subscribe
	public void onOverlayMenuClicked(OverlayMenuClicked event)
	{
		creditsInfoboxMenuHandler.onOverlayMenuClicked(event);
	}

	/** Loads the last copy of the logged-in account's collection the server sent, once per login. */
	private void loadStateIfLoggedIn()
	{
		long accountHash = client.getAccountHash();
		if (accountHash == -1L || loadedAccountHash == accountHash)
		{
			return;
		}
		stateService.load();
		tcgPanel.refresh();
		loadedAccountHash = accountHash;
	}

	private void refreshPanelOnEdt()
	{
		SwingUtilities.invokeLater(tcgPanel::refresh);
	}

	private BufferedImage buildPanelIcon()
	{
		return ImageUtil.loadImageResource(CorTcgPlugin.class, "/com/cortcg/images/sidebar.png");
	}

	@Provides
	CorTcgConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CorTcgConfig.class);
	}
}
