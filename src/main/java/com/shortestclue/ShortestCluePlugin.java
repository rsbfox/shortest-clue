package com.shortestclue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.cluescrolls.ClueScrollPlugin;
import net.runelite.client.plugins.cluescrolls.ClueScrollService;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.HotColdClue;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdSolver;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;

@PluginDescriptor(
	name = "Shortest Clue",
	description = "Integrates with Shortest Path to find and display the shortest path to your current clue scroll location.",
	tags = {"clue", "path"}
)
@PluginDependency(ClueScrollPlugin.class)
public class ShortestCluePlugin extends Plugin
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ShortestCluePlugin.class);

	/** Tiles this close to a STASH unit are in the same place: the Barrows crypts, the chambers of the pyramid. */
	private static final int SAME_PLACE_TILES = 64;

	private static final String KEY_QUERY = "shortestclue-key";

	private static final String ITEMS_QUERY = "shortestclue-items";

	@Inject
	private Client client;

	@Inject
	private PluginManager pluginManager;

	@Inject
	private ClueScrollService clueService;

	@Inject
	EventBus eventBus;

	@Inject
	private ShortestClueConfig config;

	@Inject
	private ShortestPathClient shortestPath;

	@Inject
	private ClientThread clientThread;

	@Inject
	private KillOutlines killOutlines;

	@Inject
	private ItemManager itemManager;

	@Inject
	private WorldMapPointManager worldMapPointManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private StashUnits stashUnits;

	@Inject
	private StashOverlay stashOverlay;

	@Inject
	private StashReturn stashReturn;

	@Inject
	private StashOutline stashOutline;

	@Inject
	private HotColdHelper hotCold;

	@Inject
	private FeelOverlay feelOverlay;

	private final KillSteps killSteps = new KillSteps();

	/** A clue forced by the local debug plugin; null outside development. */
	private volatile ClueScroll clueOverride;

	private Set<WorldPoint> currentDests;

	private List<Set<Integer>> currentRequiredItems = List.of();

	/** Whether the path stays up when the player gets near its end. */
	private boolean currentStayUp;

	/** The item groups Shortest Path was last asked about, or null to ask again. */
	private Set<Set<Integer>> askedAbout;

	/** Those it found neither carried nor in the bank. */
	private Set<Set<Integer>> notFound = Set.of();

	/** Whether the path shown is the trip back to a STASH unit. */
	private boolean puttingBack;

	/**
	 * The key step whose key is on the world map, or null.
	 */
	private KeySteps.KeyStep keyOnMap;

	/**
	 * Whether the emote clue's STASH unit is built but not known to be filled or empty.
	 */
	private volatile boolean stashUnknown;

	/** The last clue whose destinations failed to resolve, so the failure is logged once, not every tick. */
	private ClueScroll lastFailedClue;

	@Provides
	ShortestClueConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ShortestClueConfig.class);
	}

	public ShortestCluePlugin() {
		super();
		this.currentDests = new HashSet<>();
	}

	boolean isStashUnknown()
	{
		return stashUnknown;
	}

	/**
	 * Treats {@code clue} as the active clue instead of the one the clue scroll
	 * plugin reports. Used by the local debug plugin; pass null to stop.
	 */
	public void setClueOverride(ClueScroll clue)
	{
		this.clueOverride = clue;
	}

	@Override
	protected void startUp()
	{
		eventBus.register(stashUnits);
		eventBus.register(stashReturn);
		overlayManager.add(stashOverlay);
		overlayManager.add(stashOutline);
		eventBus.register(hotCold);
		overlayManager.add(feelOverlay);
		killOutlines.startUp();
		clientThread.invoke(() ->
		{
			stashUnits.load();
			stashReturn.load();
		});
	}

	@Subscribe
	public void onConfigChanged(final ConfigChanged event)
	{
		if (!event.getGroup().equals("shortestclue"))
		{
			return;
		}

		if (event.getKey().equals("highlightColor"))
		{
			killOutlines.rebuild();
		}
	}

	@Override
	protected void shutDown()
	{
		clearPathIfOurs();
		eventBus.unregister(hotCold);
		overlayManager.remove(feelOverlay);
		hotCold.update(null, Set.of());
		killOutlines.shutDown();
		showKeyOnMap(null);
		eventBus.unregister(stashUnits);
		eventBus.unregister(stashReturn);
		overlayManager.remove(stashOverlay);
		overlayManager.remove(stashOutline);
		stashOutline.show(null, null);
		stashUnknown = false;
	}

	@Subscribe
	public void onWidgetLoaded(final WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.BANKMAIN)
		{
			// Until now Shortest Path went by the bank as it last saw it
			this.askedAbout = null;
		}
	}

	@Subscribe
	public void onGameTick(final GameTick event)
	{
		if (client.getLocalPlayer() == null)
		{
			return;
		}

		ClueScroll clue = this.clueOverride != null ? this.clueOverride : clueService.getClue();
		Set<Integer> carried = itemIds(client.getItemContainer(InventoryID.WORN), client.getItemContainer(InventoryID.INV));
		// With hot/cold help off, a hot/cold clue paths to its spots like any other clue with several places
		hotCold.update(config.hotColdHelp() ? clue : null, carried);
		KillSteps.KillStep killStep = killSteps.current(clue, carried);
		killOutlines.show(killStep == null ? Set.of() : killStep.npcIds);
		KeySteps.KeyStep keyStep = KeySteps.current(clue, carried);
		showKeyOnMap(keyStep);
		stashUnknown = config.requireItems() && config.askStashCheck() && clue instanceof EmoteClue
			&& stashUnits.isUnknown(((EmoteClue) clue).getStashUnit());

		// The items taken out of a STASH unit for the last step go back in first
		EmoteClue putBack = stashReturn.update(clue, carried);
		if (this.puttingBack && putBack == null)
		{
			// It isn't the lost clue's path, so that setting doesn't keep it
			clearPathIfOurs();
		}
		this.puttingBack = putBack != null;
		// Else an emote clue's items waiting in its STASH unit: the path goes there first, then to the emote spot
		EmoteClue unitClue = putBack != null ? putBack : waitsInStash(clue, carried) ? (EmoteClue) clue : null;
		stashOutline.show(unitClue == null ? null : unitClue.getStashUnit(),
			putBack != null ? StashOutline.PUT_AWAY : StashOutline.TAKE_OUT);
		if (unitClue != null)
		{
			// The unit is next to the clue's emote spot, so the way there is the same
			pathTo(unitTiles(unitClue, client.getLocalPlayer().getWorldLocation()), List.of(),
				ClueDestinations.requiresWilderness(ClueDestinations.forClue(unitClue, null)), true);
			return;
		}

		if (clue == null)
		{
			if (config.clearPathOnClueLost())
			{
				clearPathIfOurs();
			}
			// The next clue's path is sent, and its items asked about, even when they're the same as this one's
			this.currentRequiredItems = null;
			this.askedAbout = null;
			return;
		}

		if (clue instanceof HotColdClue && hotCold.waiting())
		{
			// A new path now would cancel Shortest Path's answers about the ways to the spots
			clearPathIfOurs();
			return;
		}

		final Set<WorldPoint> newDests;
		try
		{
			newDests = destinations(clue, killStep, keyStep, carried);
			this.lastFailedClue = null;
		}
		catch (Exception e)
		{
			if (clue != this.lastFailedClue)
			{
				this.lastFailedClue = clue;
				log.warn("Failed to resolve clue destinations for {}", clue.getClass().getSimpleName(), e);
			}
			// The path on screen belongs to an earlier clue
			clearPathIfOurs();
			return;
		}

		if (newDests.isEmpty())
		{
			// A clue with no known location doesn't keep the last clue's path up
			clearPathIfOurs();
			return;
		}

		List<List<Set<Integer>>> itemSets = config.requireItems() ? itemSets(clue, killStep) : List.of();
		List<Set<Integer>> requiredItems = requiredItems(clue, ClueItems.missing(itemSets, carried, notFound));
		// The way to the bank for an item can start at or pass the clue's place, and an emote spot is often next to the
		// unit its items came from. Else near is enough, as places aren't exact
		boolean stayUp = clue == stashReturn.takenFor()
			|| requiredItems.stream().anyMatch(group -> Collections.disjoint(group, carried));
		pathTo(newDests, requiredItems, ClueDestinations.requiresWilderness(newDests), stayUp);
		askAbout(itemSets, carried);
	}

	/** Whether the emote clue's items are in its STASH unit, and the player doesn't carry others that will do. */
	private boolean waitsInStash(ClueScroll clue, Set<Integer> carried)
	{
		return config.requireItems() && clue instanceof EmoteClue && stashUnits.isFilled(((EmoteClue) clue).getStashUnit())
			&& !ClueItems.missing(ClueItems.sets(clue), carried, Set.of()).isEmpty();
	}

	/** Where to go for the emote clue's STASH unit. */
	static Set<WorldPoint> unitTiles(EmoteClue clue, WorldPoint player)
	{
		STASHUnit unit = clue.getStashUnit();
		if ((unit == STASHUnit.BARROWS_CHEST || unit == STASHUnit._7TH_CHAMBER_OF_JALSAVRAH)
			&& unit.getWorldPoints()[0].distanceTo2D(player) > SAME_PLACE_TILES)
		{
			// The way in changes, so it's the entrance until the player is inside, like for the emote spot
			return ClueDestinations.forClue(clue, null);
		}
		return StashUnits.tiles(unit);
	}

	/** Where the clue step goes now. */
	private Set<WorldPoint> destinations(ClueScroll clue, KillSteps.KillStep killStep, KeySteps.KeyStep keyStep,
		Set<Integer> carried)
	{
		if (keyStep != null)
		{
			// Get the key first; once it is picked up, the path goes on to the chest
			return keyStep.npcLocations;
		}
		if (clue instanceof HotColdClue)
		{
			if (hotCold.feelTile() != null)
			{
				// The tile to feel the strange device on next; once no reading helps, the spots still possible
				return Set.of(hotCold.feelTile());
			}
			HotColdSolver solver = ((HotColdClue) clue).getHotColdSolver();
			if (solver.getLastWorldPoint() != null || mayHaveDevice((HotColdClue) clue, carried))
			{
				return HotColdPlanner.outsideWildernessFirst(solver.getPossibleLocations()).stream()
					.map(HotColdLocation::getWorldPoint).collect(Collectors.toSet());
			}
			// Else RuneLite's place is who gives the device
		}
		return killStep != null && !killStep.places.isEmpty() ? killStep.places
			: ClueDestinations.forClue(clue, clueScrollPlugin());
	}

	/** Whether the player carries the strange device, or Shortest Path may bring it. */
	private boolean mayHaveDevice(HotColdClue clue, Set<Integer> carried)
	{
		Set<Integer> device = HotColdHelper.device(clue);
		return carried.containsAll(device) || config.requireItems() && !notFound.contains(device);
	}

	/** The sets of items that will do for the clue step, as groups: a set needs any one item of each of its groups. */
	private static List<List<Set<Integer>>> itemSets(ClueScroll clue, KillSteps.KillStep killStep)
	{
		if (killStep != null)
		{
			return List.of(killStep.items);
		}
		if (clue instanceof HotColdClue && ((HotColdClue) clue).getHotColdSolver().getPossibleLocations().size() > 1)
		{
			// It narrows down the spots; the last one only needs digging
			return List.of(List.of(HotColdHelper.device((HotColdClue) clue)));
		}
		return ClueItems.sets(clue);
	}

	private List<Set<Integer>> requiredItems(ClueScroll clue, List<Set<Integer>> itemsToBring)
	{
		List<Set<Integer>> items = new ArrayList<>(itemsToBring);
		if (clue instanceof HotColdClue)
		{
			// Without the device, the path goes to who gives it
			items.removeAll(notFound);
		}
		// Shortest Path names every item of a group it can't find, so leave it one
		items.replaceAll(group -> notFound.contains(group) ? Set.of(Collections.min(group)) : group);
		// A digging dog following the player does the spade's job
		if (config.requireItems() && clue.isRequiresSpade() && !DiggingDogs.canDig(client.getFollower()))
		{
			// Any spade can dig, including the Eastfloor spade from the 2023 Easter event
			items.add(Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE));
		}
		return items;
	}

	/** Asks Shortest Path which of the items that aren't carried it finds. */
	private void askAbout(List<List<Set<Integer>>> itemSets, Set<Integer> carried)
	{
		Set<Set<Integer>> items = itemSets.stream().flatMap(List::stream)
			.filter(group -> Collections.disjoint(group, carried)).collect(Collectors.toSet());
		if (!items.isEmpty() && !items.equals(this.askedAbout))
		{
			this.askedAbout = items;
			// The answer is the same for any place, but there's none for a place it can't reach, unlike this one
			WorldPoint here = client.getLocalPlayer().getWorldLocation();
			shortestPath.query(ITEMS_QUERY, here, Set.of(here), List.copyOf(items));
		}
	}

	private void clearPathIfOurs()
	{
		if (this.currentDests.isEmpty())
		{
			return;
		}
		this.currentDests.clear();
		shortestPath.clearPath();
	}

	private void pathTo(Set<WorldPoint> targets, List<Set<Integer>> requiredItems, boolean wildernessRequired, boolean stayUp)
	{
		if (targets.equals(this.currentDests) && requiredItems.equals(this.currentRequiredItems) && stayUp == this.currentStayUp)
		{
			return;
		}

		this.currentDests = new HashSet<>(targets);
		this.currentRequiredItems = List.copyOf(requiredItems);
		this.currentStayUp = stayUp;
		shortestPath.requestPath(client.getLocalPlayer().getWorldLocation(), targets, requiredItems, wildernessRequired, stayUp);
		if (keyOnMap != null && targets.equals(keyOnMap.npcLocations) && targets.size() > 1)
		{
			// Which spot the path goes to. After the path, which cancels the questions before it
			shortestPath.query(KEY_QUERY, client.getLocalPlayer().getWorldLocation(), targets, List.of());
		}
	}

	@Subscribe
	public void onPluginMessage(final PluginMessage event)
	{
		if (!ShortestPathClient.isQueryResult(event))
		{
			return;
		}
		Map<String, Object> answer = event.getData();
		if (KEY_QUERY.equals(answer.get("id")) && answer.get("target") instanceof WorldPoint)
		{
			markKeyAt((WorldPoint) answer.get("target"));
		}
		if (ITEMS_QUERY.equals(answer.get("id")))
		{
			if ("CANCELLED".equals(answer.get("reason")))
			{
				// By a newer path
				this.askedAbout = null;
				return;
			}
			this.notFound = ShortestPathClient.missingItems(event);
		}
	}

	/**
	 * Puts the key on the world map where the NPC that drops it is, or takes it off (null). Only changed when the step
	 * changes, so the key doesn't flicker at the map's edge.
	 */
	private void showKeyOnMap(KeySteps.KeyStep keyStep)
	{
		if (keyStep == keyOnMap)
		{
			return;
		}
		keyOnMap = keyStep;
		worldMapPointManager.removeIf(KeyMapPoint.class::isInstance);
		if (keyStep != null && keyStep.npcLocations.size() == 1)
		{
			// With several spots, pathTo asks which one
			keyStep.npcLocations.forEach(this::markKeyAt);
		}
	}

	private void markKeyAt(WorldPoint npcLocation)
	{
		// The step may have moved on since Shortest Path was asked
		if (keyOnMap != null && keyOnMap.npcLocations.contains(npcLocation))
		{
			worldMapPointManager.add(new KeyMapPoint(npcLocation, itemManager.getImage(keyOnMap.keyItemId)));
		}
	}

	private static Set<Integer> itemIds(ItemContainer... containers)
	{
		return Arrays.stream(containers).filter(Objects::nonNull)
			.flatMap(container -> Arrays.stream(container.getItems()))
			.map(Item::getId)
			.collect(Collectors.toSet());
	}

	/**
	 * The built-in Clue Scroll plugin, looked up when needed: a side-loaded plugin is created
	 * before the built-in plugins' config is bound, so it can't be injected.
	 */
	private ClueScrollPlugin clueScrollPlugin()
	{
		return pluginManager.getPlugins().stream()
			.filter(ClueScrollPlugin.class::isInstance)
			.map(ClueScrollPlugin.class::cast)
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("Clue Scroll plugin is not loaded"));
	}
}
