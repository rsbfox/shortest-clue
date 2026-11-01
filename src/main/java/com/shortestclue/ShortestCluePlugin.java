package com.shortestclue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntPredicate;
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
import net.runelite.client.plugins.cluescrolls.clues.item.ItemRequirement;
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

	private final KillSteps killSteps = new KillSteps();

	/** A clue forced by the local debug plugin; null outside development. */
	private volatile ClueScroll clueOverride;

	private Set<WorldPoint> currentDests;

	private List<Set<Integer>> currentRequiredItems = List.of();

	/** Whether the path stays up when the player gets near its end. */
	private boolean currentStayUp;

	/** The item groups Shortest Path was last asked about, or null to ask again. */
	private List<Set<Integer>> askedAbout;

	/** Those it found neither carried nor in the bank. */
	private Set<Set<Integer>> notFound = Set.of();

	/**
	 * The key step whose key is on the world map, or null.
	 */
	private KeySteps.KeyStep keyOnMap;

	private EmoteClue emoteItemsClue;

	private Item[] emoteItemsCarried;

	private List<Set<Integer>> emoteItems = List.of();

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
		overlayManager.add(stashOverlay);
		killOutlines.startUp();
		clientThread.invoke(stashUnits::load);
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
		killOutlines.shutDown();
		showKeyOnMap(null);
		eventBus.unregister(stashUnits);
		overlayManager.remove(stashOverlay);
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
		KillSteps.KillStep killStep = killSteps.current(clue, carried);
		killOutlines.show(killStep == null ? Set.of() : killStep.npcIds);
		KeySteps.KeyStep keyStep = KeySteps.current(clue, carried);
		showKeyOnMap(keyStep);
		stashUnknown = config.requireItems() && config.askStashCheck() && clue instanceof EmoteClue
			&& stashUnits.isUnknown(((EmoteClue) clue).getStashUnit());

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

		final Set<WorldPoint> newDests;
		try
		{
			newDests = destinations(clue, killStep, keyStep);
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

		List<Set<Integer>> itemsToBring = config.requireItems() ? itemsToBring(clue, killStep, carried) : List.of();
		List<Set<Integer>> requiredItems = requiredItems(clue, itemsToBring);
		// The way to the bank for an item can start at or pass the clue's place. Else near is enough, as places aren't exact
		boolean stayUp = requiredItems.stream().anyMatch(group -> Collections.disjoint(group, carried));
		if (!newDests.equals(this.currentDests) || !requiredItems.equals(this.currentRequiredItems)
			|| stayUp != this.currentStayUp)
		{
			pathTo(newDests, requiredItems, stayUp);
		}
		askAbout(itemsToBring);
	}

	/** Where the clue step goes now. */
	private Set<WorldPoint> destinations(ClueScroll clue, KillSteps.KillStep killStep, KeySteps.KeyStep keyStep)
	{
		if (keyStep != null)
		{
			// Get the key first; once it is picked up, the path goes on to the chest
			return keyStep.npcLocations;
		}
		return killStep != null && !killStep.places.isEmpty() ? killStep.places
			: ClueDestinations.forClue(clue, clueScrollPlugin());
	}

	/** What the clue step needs and the player doesn't carry, as groups of which any one item will do. */
	private List<Set<Integer>> itemsToBring(ClueScroll clue, KillSteps.KillStep killStep, Set<Integer> carried)
	{
		if (clue instanceof EmoteClue)
		{
			return emoteItems((EmoteClue) clue);
		}
		Set<Integer> asked = ClueItems.forClue(clue);
		List<Set<Integer>> items = killStep != null ? killStep.items : asked != null ? List.of(asked) : List.of();
		return items.stream().filter(group -> Collections.disjoint(group, carried)).collect(Collectors.toList());
	}

	private List<Set<Integer>> requiredItems(ClueScroll clue, List<Set<Integer>> itemsToBring)
	{
		List<Set<Integer>> items = new ArrayList<>(itemsToBring);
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

	/**
	 * The emote clue's items Shortest Path brings: none when they wait in the clue's STASH unit.
	 */
	private List<Set<Integer>> emoteItems(EmoteClue clue)
	{
		return stashUnits.isFilled(clue.getStashUnit()) ? List.of() : emoteItemsMissing(clue);
	}

	/**
	 * The emote clue's items that the player neither wears nor carries, worked out again only when the clue or
	 * those items change.
	 */
	private List<Set<Integer>> emoteItemsMissing(EmoteClue clue)
	{
		Item[] carried = carriedItems();
		if (clue != emoteItemsClue || !Arrays.equals(carried, emoteItemsCarried))
		{
			emoteItemsClue = clue;
			emoteItemsCarried = carried;
			emoteItems = itemsNeeded(clue.getItemRequirements(), carried, client.getItemCount(),
				id -> client.getItemDefinition(id).getNote() != -1);
		}
		return emoteItems;
	}

	/**
	 * What the player wears, then what they carry, the way RuneLite's emote clue overlay checks them.
	 */
	private Item[] carriedItems()
	{
		Item[] worn = clueScrollPlugin().getEquippedItems() != null ? clueScrollPlugin().getEquippedItems() : new Item[0];
		Item[] inventory = clueScrollPlugin().getInventoryItems() != null ? clueScrollPlugin().getInventoryItems() : new Item[0];
		return withItems(worn, Arrays.asList(inventory));
	}

	/**
	 * The items still needed for the requirements that what the player wears and carries doesn't meet, as groups:
	 * every group is needed, and any one item of a group will do (e.g. any charge of a ring). When several sets
	 * will do, one of them is asked for. A requirement no item can meet ("nothing on your head") is left out.
	 * The bank isn't looked at: Shortest Path checks it, and visits a bank first when the items are there.
	 *
	 * @param noted whether an item id is a noted copy, which can't be worn, so it's never asked for
	 */
	static List<Set<Integer>> itemsNeeded(ItemRequirement[] requirements, Item[] carried, int itemCount, IntPredicate noted)
	{
		List<Set<Integer>> groups = new ArrayList<>();
		for (ItemRequirement requirement : requirements)
		{
			if (requirement.fulfilledBy(carried))
			{
				continue;
			}

			List<Item> candidates = new ArrayList<>();
			for (int id = 0; id < itemCount; id++)
			{
				if (requirement.fulfilledBy(id) && !noted.test(id))
				{
					candidates.add(new Item(id, 1));
				}
			}
			if (!requirement.fulfilledBy(withItems(carried, candidates)))
			{
				continue;
			}

			// One way to meet it: keep only the items it can't do without, e.g. one item for "any of these"
			List<Item> picked = new ArrayList<>(candidates);
			for (Item item : candidates)
			{
				picked.remove(item);
				if (!requirement.fulfilledBy(withItems(carried, picked)))
				{
					picked.add(item);
				}
			}

			// Each picked item may be swapped for any item that does the same job, e.g. another charge
			for (Item item : picked)
			{
				List<Item> others = new ArrayList<>(picked);
				others.remove(item);
				Set<Integer> group = new LinkedHashSet<>();
				for (Item candidate : candidates)
				{
					others.add(candidate);
					if (requirement.fulfilledBy(withItems(carried, others)))
					{
						group.add(candidate.getId());
					}
					others.remove(others.size() - 1);
				}
				groups.add(group);
			}
		}
		return groups;
	}

	private static Item[] withItems(Item[] items, List<Item> more)
	{
		Item[] all = Arrays.copyOf(items, items.length + more.size());
		for (int i = 0; i < more.size(); i++)
		{
			all[items.length + i] = more.get(i);
		}
		return all;
	}

	/** Asks Shortest Path which of these items it finds. */
	private void askAbout(List<Set<Integer>> items)
	{
		if (!items.isEmpty() && !items.equals(this.askedAbout))
		{
			this.askedAbout = items;
			// The answer is the same for any place, but there's none for a place it can't reach, unlike this one
			WorldPoint here = client.getLocalPlayer().getWorldLocation();
			shortestPath.query(ITEMS_QUERY, here, Set.of(here), items);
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

	private void pathTo(Set<WorldPoint> targets, List<Set<Integer>> requiredItems, boolean stayUp)
	{
		if (client.getLocalPlayer() == null || targets == null || targets.isEmpty())
		{
			return;
		}

		this.currentDests = new HashSet<>(targets);
		this.currentRequiredItems = List.copyOf(requiredItems);
		this.currentStayUp = stayUp;
		shortestPath.requestPath(client.getLocalPlayer().getWorldLocation(), targets, requiredItems,
			ClueDestinations.requiresWilderness(targets), stayUp);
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
