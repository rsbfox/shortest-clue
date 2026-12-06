package com.shortestclue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.cluescrolls.ClueScrollPlugin;
import net.runelite.client.plugins.cluescrolls.ClueScrollService;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;

@PluginDescriptor(
	name = "Shortest Clue",
	description = "Integrates with Shortest Path to find and display the shortest path to your current clue scroll location.",
	tags = {"clue", "path"}
)
@PluginDependency(ClueScrollPlugin.class)
public class ShortestCluePlugin extends Plugin
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ShortestCluePlugin.class);

	@Inject
	private Client client;

	@Inject
	private PluginManager pluginManager;

	@Inject
	private ClueScrollService clueService;

	/** A clue forced by the local debug plugin; null outside development. */
	private volatile ClueScroll clueOverride;

	@Inject
	private ShortestClueConfig config;

	@Inject
	private ShortestPathClient shortestPath;

	@Inject
	private ClientThread clientThread;

	@Inject
	private KillOutlines killOutlines;

	private Set<WorldPoint> currentDests;

	/** The last clue whose destinations failed to resolve, so the failure is logged once, not every tick. */
	private ClueScroll lastFailedClue;

	// What the path shown is for: the clue
	private Object pathOwner;

	private List<Set<Integer>> currentRequiredItems = List.of();

	/**
	 * The id of the query asking Shortest Path which required items it finds, while the path waits for its answer.
	 */
	private String itemsQuery;

	private int itemsQueryCount;

	private int itemsQueryTicks;

	private int itemsQueryRetries;

	/**
	 * The items sent with the shown path, where a group Shortest Path found nowhere is cut to one item; null until
	 * the path to the current targets is sent.
	 */
	private List<Set<Integer>> shownItems;

	/**
	 * Whether the bank changed since Shortest Path was last asked which items it finds.
	 */
	private boolean bankChanged;

	/** Any spade can dig, including the Eastfloor spade from the 2023 Easter event. */
	private static final Set<Integer> SPADES = Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE);

	/**
	 * Elite "kill" steps have no location in RuneLite, so they path to the nearest place the monster is
	 * found, keyed by the clue text. Places are the spawns listed on each monster's OSRS Wiki page, one
	 * tile per group of spawns; areas only open on a Slayer task or during a quest are left out.
	 */
	static final Map<String, Set<WorldPoint>> KILL_LOCATIONS = Map.ofEntries(
		// Aberrant or Deviant spectre (Wiki: Deviant spectre, Aberrant spectre)
		Map.entry("You'll have to plug your nose if you use this source of herbs.", Set.of(
			new WorldPoint(1651, 9989, 0), // Catacombs of Kourend
			new WorldPoint(1609, 10011, 0), // Catacombs of Kourend
			new WorldPoint(2055, 9209, 0), // Deepfin Mine
			new WorldPoint(3428, 3543, 1) // Slayer Tower
		)),
		// Ankou (Wiki: Ankou)
		Map.entry("Ghostly bones.", Set.of(
			new WorldPoint(1643, 9996, 0), // Catacombs of Kourend
			new WorldPoint(2056, 9173, 0), // Deepfin Mine
			new WorldPoint(2977, 3748, 0), // The Forgotten Cemetery
			new WorldPoint(2322, 5227, 0), // Stronghold of Security: Sepulchre of Death
			new WorldPoint(2326, 5201, 0), // Stronghold of Security: Sepulchre of Death
			new WorldPoint(2359, 5241, 0), // Stronghold of Security: Sepulchre of Death
			new WorldPoint(3361, 10076, 0) // Wilderness Slayer Cave
		)),
		// Waterfiend (Wiki: Waterfiend)
		Map.entry("Let's hope you don't meet a watery death when you encounter this fiend.", Set.of(
			new WorldPoint(1752, 5351, 0), // Ancient Cavern
			new WorldPoint(3163, 12454, 0), // Iorwerth Dungeon
			new WorldPoint(3187, 12451, 0), // Iorwerth Dungeon
			new WorldPoint(3179, 12475, 0) // Iorwerth Dungeon
		)),
		// Basilisk (Wiki: Basilisk, Basilisk Knight)
		Map.entry("Reflection is the weakness for these eyes of evil.", Set.of(
			new WorldPoint(2742, 10008, 0), // Fremennik Slayer Dungeon
			new WorldPoint(2467, 10398, 0), // Jormungand's Prison
			new WorldPoint(2421, 10384, 0) // Jormungand's Prison
		)),
		// Rock crab (Wiki: Rock Crab)
		Map.entry("You might have to turn over a few stones to progress.", Set.of(
			new WorldPoint(2687, 3724, 0), // North of Rellekka
			new WorldPoint(2529, 3740, 0), // Waterbirth Island
			new WorldPoint(2521, 3756, 0), // Waterbirth Island
			new WorldPoint(2531, 3721, 0), // Waterbirth Island
			new WorldPoint(1204, 3557, 0), // West of Mount Quidamortem
			new WorldPoint(2456, 10161, 0), // Waterbirth Island Dungeon
			new WorldPoint(2748, 10166, 0), // Brine Rat Cavern
			new WorldPoint(2739, 10153, 0), // Brine Rat Cavern
			new WorldPoint(2706, 10159, 0), // Brine Rat Cavern
			new WorldPoint(2650, 2411, 0) // Charred Island
		)),
		// Bloodveld (Wiki: Bloodveld, Mutated Bloodveld)
		Map.entry("You'll get licked.", Set.of(
			new WorldPoint(2886, 5323, 2), // God Wars Dungeon
			new WorldPoint(2886, 5359, 2), // God Wars Dungeon
			new WorldPoint(2928, 5356, 2), // God Wars Dungeon
			new WorldPoint(2845, 5283, 2), // God Wars Dungeon
			new WorldPoint(2873, 5299, 2), // God Wars Dungeon
			new WorldPoint(2854, 5355, 2), // God Wars Dungeon
			new WorldPoint(2862, 5336, 2), // God Wars Dungeon
			new WorldPoint(3572, 9741, 0), // Meiyerditch Laboratories
			new WorldPoint(3594, 9742, 0), // Meiyerditch Laboratories
			new WorldPoint(3417, 3565, 1), // Slayer Tower
			new WorldPoint(3036, 10139, 0), // Wilderness God Wars Dungeon
			new WorldPoint(2092, 10096, 0), // Buccaneers' Laboratory
			new WorldPoint(1631, 10032, 0), // Catacombs of Kourend
			new WorldPoint(1678, 10073, 0), // Catacombs of Kourend
			new WorldPoint(1691, 10016, 0), // Catacombs of Kourend
			new WorldPoint(3239, 12433, 0) // Iorwerth Dungeon
		)),
		// Aviansie (Wiki: Aviansie)
		Map.entry("You will have to fly high where a sword cannot help you.", Set.of(
			new WorldPoint(2855, 5283, 2), // God Wars Dungeon
			new WorldPoint(3025, 10152, 0) // Wilderness God Wars Dungeon
		)),
		// Green or brutal green dragon (Wiki: Green dragon, Brutal green dragon)
		Map.entry("Mix yellow with blue and add heat, make sure you bring protection.", Set.of(
			new WorldPoint(3339, 3694, 0), // East of the Bone Yard
			new WorldPoint(2982, 3618, 0), // West of the Dark Warriors' Fortress
			new WorldPoint(3140, 3700, 0), // North of the Graveyard of Shadows
			new WorldPoint(3158, 3708, 0), // North of the Graveyard of Shadows
			new WorldPoint(3078, 3810, 0), // South of the Lava Maze
			new WorldPoint(3107, 3812, 0), // South of the Lava Maze
			new WorldPoint(3415, 10068, 0), // Wilderness Slayer Cave
			new WorldPoint(3396, 10119, 0), // Wilderness Slayer Cave
			new WorldPoint(1939, 8991, 1), // Myths' Guild basement
			new WorldPoint(1771, 5340, 0) // Ancient Cavern
		)),
		// Crocodile (Wiki: Crocodile)
		Map.entry("In a while...", Set.of(
			new WorldPoint(3347, 2927, 0), // Along the River Elid
			new WorldPoint(3301, 2920, 0), // Along the River Elid
			new WorldPoint(3268, 2854, 0), // Along the River Elid
			new WorldPoint(3190, 2825, 0), // Near the Ruins of Unkah
			new WorldPoint(3421, 2772, 0) // Near the Ruins of Ullek
		)),
		// Hellhound (Wiki: Hellhound)
		Map.entry("A demon's best friend holds the next step of this clue.", Set.of(
			new WorldPoint(3176, 3950, 0), // Outside the Wilderness Resource Area
			new WorldPoint(3180, 3917, 0), // Outside the Wilderness Resource Area
			new WorldPoint(2740, 9688, 0), // Witchaven Dungeon
			new WorldPoint(2861, 9837, 0), // Taverley Dungeon
			new WorldPoint(1643, 10063, 0), // Catacombs of Kourend
			new WorldPoint(2629, 8864, 0), // Charred Dungeon
			new WorldPoint(1340, 10198, 2), // Karuulm Slayer Dungeon
			new WorldPoint(2078, 10070, 0), // Buccaneers' Laboratory
			new WorldPoint(2881, 5324, 2), // God Wars Dungeon
			new WorldPoint(2837, 5335, 2), // God Wars Dungeon
			new WorldPoint(2892, 5302, 2), // God Wars Dungeon
			new WorldPoint(2915, 5345, 2), // God Wars Dungeon
			new WorldPoint(3440, 10085, 0) // Wilderness Slayer Cave
		)),
		// Frost nagua (Wiki: Frost Nagua)
		Map.entry("Banish a chilling spirit.", Set.of(
			new WorldPoint(1638, 9630, 0) // Ruins of Tapoyauik
		)),
		// Earthen nagua (Wiki: Earthen Nagua)
		Map.entry("Crush the spirited earth.", Set.of(
			new WorldPoint(1291, 9415, 1), // Tonali Cavern
			new WorldPoint(1295, 9370, 0), // Tonali Cavern
			new WorldPoint(1333, 9378, 0) // Tonali Cavern
		))
	);

	/**
	 * The ferocious barbarian spirit step: kill a barbarian in the Ancient Cavern for mangled bones, then burn
	 * them on a pyre ship, where the spirit appears.
	 */
	static final String BARBARIAN_SPIRIT_STEP = "Surround my bones in fire, ontop the wooden pyre. Finally lay me to rest, before my one last test.";

	/** The barbarians that drop the mangled bones (Wiki: Confused barbarian, Lost barbarian). */
	static final Set<WorldPoint> MANGLED_BONES_BARBARIANS = Set.of(
		new WorldPoint(1767, 5345, 0), // Confused barbarian, Ancient Cavern
		new WorldPoint(1761, 5322, 0) // Lost barbarian, Ancient Cavern
	);

	/** The pyre sites by Otto's Grotto (Wiki: Funeral pyre (Barbarian)). */
	static final Set<WorldPoint> PYRE_SITES = Set.of(
		new WorldPoint(2519, 3519, 0),
		new WorldPoint(2507, 3518, 0),
		new WorldPoint(2503, 3499, 0)
	);

	static final Set<Integer> MANGLED_BONES = Set.of(ItemID.BRUT_BARBARIAN_BONES_BAD);

	/** The confused and lost barbarians, whose mangled bones the barbarian spirit step needs (game cache NPCs). */
	static final Set<Integer> MANGLED_BONES_BARBARIAN_NPCS = Set.of(2920, 2921);

	/** The ferocious barbarian spirit (the game cache's clue helper table 20, row 822). */
	static final Set<Integer> BARBARIAN_SPIRIT_NPCS = Set.of(5566);

	/**
	 * The NPCs that count for each kill step, keyed by the clue text, from the game cache's clue helper table for
	 * kill steps (table 20, cache 2777; row in the comment). The barbarian spirit step is handled on its own.
	 */
	static final Map<String, Set<Integer>> KILL_NPCS = Map.ofEntries(
		// Row 818: Deviant, Repugnant, Aberrant and Abhorrent spectre
		Map.entry("You'll have to plug your nose if you use this source of herbs.", Set.of(7279, 7403, 2, 3, 4, 5, 6, 7, 7402)),
		// Row 819: Ankou, Dark Ankou
		Map.entry("Ghostly bones.", Set.of(7257, 7296, 2514, 2515, 2516, 2517, 2518, 2519, 6608, 7864)),
		// Row 820: Waterfiend
		Map.entry("Let's hope you don't meet a watery death when you encounter this fiend.", Set.of(2916, 2917)),
		// Row 821: Basilisk Youngling, Basilisk, Monstrous Basilisk, Basilisk Knight, Bakuna, Typhor, Vritra
		Map.entry("Reflection is the weakness for these eyes of evil.",
			Set.of(9282, 9283, 9284, 9285, 9286, 9287, 9288, 9293, 9294, 9295, 9296, 9297, 417, 418)),
		// Row 823: Rock Crab
		Map.entry("You might have to turn over a few stones to progress.", Set.of(100, 102)),
		// Row 824: Bloodveld, Mutated Bloodveld
		Map.entry("You'll get licked.", Set.of(3138, 7276, 9610, 9611, 484, 485, 486, 487)),
		// Row 825: Aviansie
		Map.entry("You will have to fly high where a sword cannot help you.",
			Set.of(3169, 3170, 3171, 3172, 3173, 3174, 3175, 3176, 3177, 3178, 3179, 3180, 3181, 3182, 3183)),
		// Row 826: Green dragon, Brutal green dragon
		Map.entry("Mix yellow with blue and add heat, make sure you bring protection.",
			Set.of(7868, 7869, 7870, 260, 261, 262, 263, 264, 2918)),
		// Row 827: Crocodile
		Map.entry("In a while...", Set.of(4184)),
		// Row 828: Cerberus, Hellhound
		Map.entry("A demon's best friend holds the next step of this clue.", Set.of(5862, 7256, 7877, 104, 105)),
		// Row 3688: Frost Nagua
		Map.entry("Banish a chilling spirit.", Set.of(13788)),
		// Row 5181: Earthen Nagua
		Map.entry("Crush the spirited earth.", Set.of(14420, 14421)),
		// Row 7070: Shellbane gryphon (RuneLite has its place)
		Map.entry("Their bane awaits, but don't be going in there without permission.", Set.of(14860))
	);

	/**
	 * Game ticks (3 minutes) the path stays at the pyre after the mangled bones leave the inventory: burning them
	 * takes the bones and the logs, and the spirit disappears if not killed within about 3 minutes, after which new
	 * bones are needed (Wiki: Ferocious barbarian spirit).
	 */
	static final int BARBARIAN_SPIRIT_TICKS = 300;

	/** Game ticks left at the pyre since the mangled bones were last carried; 0 off the barbarian spirit step. */
	private int barbarianSpiritTicksLeft;

	/**
	 * Items a kill step can't be done without, keyed by the clue text: every group is needed, and any one item of a
	 * group will do, with RuneLite's variations of it (e.g. every Slayer helmet).
	 */
	static final Map<String, List<Set<Integer>>> KILL_ITEMS = Map.of(
		// Wiki: Aberrant spectre, Deviant spectre (a nose peg or Slayer helmet is required)
		"You'll have to plug your nose if you use this source of herbs.", List.of(
			anyOf(ItemID.SLAYER_NOSEPEG, ItemID.SLAYER_HELM)),
		// Wiki: Basilisk, Basilisk Knight (players must equip a mirror shield or V's shield)
		"Reflection is the weakness for these eyes of evil.", List.of(
			anyOf(ItemID.SLAYER_MIRROR_SHIELD, ItemID.V_SHIELD)),
		// Wiki: Barbarian Training (a pyre ship needs any woodcutting axe, logs and a tinderbox), Axe
		BARBARIAN_SPIRIT_STEP, List.of(
			anyOf(ItemID.BRONZE_AXE, ItemID.IRON_AXE, ItemID.STEEL_AXE, ItemID.BLACK_AXE, ItemID.MITHRIL_AXE,
				ItemID.ADAMANT_AXE, ItemID.RUNE_AXE, ItemID.DRAGON_AXE, ItemID.CRYSTAL_AXE,
				ItemID.BRONZE_AXE_2H, ItemID.IRON_AXE_2H, ItemID.STEEL_AXE_2H, ItemID.BLACK_AXE_2H, ItemID.MITHRIL_AXE_2H,
				ItemID.ADAMANT_AXE_2H, ItemID.RUNE_AXE_2H, ItemID.DRAGON_AXE_2H, ItemID.CRYSTAL_AXE_2H,
				ItemID.ANMA_AXE, ItemID.TRAIL_GILDED_AXE, ItemID.INFERNAL_AXE, ItemID._3A_AXE, ItemID._3A_AXE_2H),
			anyOf(ItemID.LOGS, ItemID.ACHEY_TREE_LOGS, ItemID.OAK_LOGS, ItemID.WILLOW_LOGS, ItemID.TEAK_LOGS,
				ItemID.ARCTIC_PINE_LOG, ItemID.MAPLE_LOGS, ItemID.MAHOGANY_LOGS, ItemID.YEW_LOGS, ItemID.CAMPHOR_LOGS,
				ItemID.MAGIC_LOGS, ItemID.IRONWOOD_LOGS, ItemID.REDWOOD_LOGS, ItemID.ROSEWOOD_LOGS),
			anyOf(ItemID.TINDERBOX))
	);

	private static Set<Integer> anyOf(int... itemIds)
	{
		// In the order given, which is the order Shortest Path names them in
		Set<Integer> items = new LinkedHashSet<>();
		for (int itemId : itemIds)
		{
			items.addAll(ItemVariationMapping.getVariations(itemId));
		}
		return Collections.unmodifiableSet(items);
	}

	/**
	 * Game ticks to wait for Shortest Path's answer to an items query before the path goes with every item.
	 */
	private static final int ITEMS_QUERY_TICKS = 10;

	/**
	 * Times an items query is asked again after a new Shortest Path path cancelled it.
	 */
	private static final int ITEMS_QUERY_RETRIES = 3;

	@Provides
	ShortestClueConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ShortestClueConfig.class);
	}

	public ShortestCluePlugin() {
		super();
		this.currentDests = new HashSet<>();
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
		killOutlines.startUp();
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
			clientThread.invoke(killOutlines::rebuild);
		}
	}

	@Override
	protected void shutDown()
	{
		clearPathIfOurs();
		killOutlines.shutDown();
	}

	@Subscribe
	public void onGameTick(final GameTick event)
	{
		if (itemsQuery != null && ++itemsQueryTicks > ITEMS_QUERY_TICKS)
		{
			// No answer, e.g. from a Shortest Path without queries: a path not shown yet goes with every item
			itemsQuery = null;
			if (shownItems == null)
			{
				sendPath(currentRequiredItems);
			}
		}

		ClueScroll clue = this.clueOverride != null ? this.clueOverride : clueService.getClue();
		updateBarbarianSpirit(clue);
		killOutlines.show(npcsToKill(clue));

		if (clue == null)
		{
			// No answer or bank change brings back a path for a clue that's gone
			itemsQuery = null;
			shownItems = null;
			if (config.clearPathOnClueLost())
			{
				clearPathIfOurs();
			}
			return;
		}

		final Set<WorldPoint> newDests;
		try
		{
			newDests = computeDestinations(clue);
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

		List<Set<Integer>> requiredItems = requiredItems(clue);
		// A clue with no known place doesn't keep the last clue's path up
		if (newDests.isEmpty()) {
			clearPathIfOurs();
		}
		else if (!newDests.equals(this.currentDests) || !requiredItems.equals(this.currentRequiredItems)) {
			pathFor(clue, newDests, requiredItems);
		}
		else if (itemsQuery == null && !newDests.isEmpty())
		{
			if (shownItems == null)
			{
				// Not sent yet, e.g. no player when the answer came
				showPath();
			}
			else if (bankChanged && !shownItems.equals(currentRequiredItems))
			{
				// The bank may now hold another item of a group that was cut to one item
				itemsQueryRetries = 0;
				askWhichItemsAreFound();
			}
		}
	}

	/**
	 * The items needed for the clue step, as groups: every group is needed, and any one item of a group will do.
	 */
	private List<Set<Integer>> requiredItems(ClueScroll clue)
	{
		List<Set<Integer>> items = new ArrayList<>();
		// A digging dog following the player does the spade's job
		if (config.requireItems() && clue.isRequiresSpade() && !DiggingDogs.canDig(client.getFollower()))
		{
			items.add(SPADES);
		}
		if (config.requireItems() && clue instanceof CrypticClue)
		{
			items.addAll(killItemsNeeded((CrypticClue) clue));
		}
		return items;
	}

	/**
	 * The kill step's item groups that the player neither wears nor carries; Shortest Path looks in the bank.
	 */
	List<Set<Integer>> killItemsNeeded(CrypticClue clue)
	{
		if (BARBARIAN_SPIRIT_STEP.equals(clue.getText()) && barbarianSpiritUp())
		{
			return List.of();
		}
		List<Set<Integer>> needed = new ArrayList<>();
		for (Set<Integer> group : KILL_ITEMS.getOrDefault(clue.getText(), List.of()))
		{
			if (!hasAny(group))
			{
				needed.add(group);
			}
		}
		return needed;
	}

	/**
	 * Called once a game tick: on the barbarian spirit step, restarts the spirit's time while the mangled bones are
	 * carried and counts it down once they are gone.
	 */
	void updateBarbarianSpirit(ClueScroll clue)
	{
		if (!(clue instanceof CrypticClue) || !BARBARIAN_SPIRIT_STEP.equals(((CrypticClue) clue).getText()))
		{
			barbarianSpiritTicksLeft = 0;
		}
		else if (hasAny(MANGLED_BONES))
		{
			barbarianSpiritTicksLeft = BARBARIAN_SPIRIT_TICKS;
		}
		else if (barbarianSpiritTicksLeft > 0)
		{
			barbarianSpiritTicksLeft--;
		}
	}

	/**
	 * The NPCs (ids) the clue step needs killed now: on the barbarian spirit step the barbarians until the bones are
	 * carried, then the spirit.
	 */
	Set<Integer> npcsToKill(ClueScroll clue)
	{
		if (!(clue instanceof CrypticClue))
		{
			return Set.of();
		}
		String text = ((CrypticClue) clue).getText();
		if (BARBARIAN_SPIRIT_STEP.equals(text))
		{
			return hasAny(MANGLED_BONES) || barbarianSpiritUp() ? BARBARIAN_SPIRIT_NPCS : MANGLED_BONES_BARBARIAN_NPCS;
		}
		return KILL_NPCS.getOrDefault(text, Set.of());
	}

	/** Whether the mangled bones were burned less than the spirit's time ago, so the spirit is at the pyre. */
	private boolean barbarianSpiritUp()
	{
		return barbarianSpiritTicksLeft > 0 && !hasAny(MANGLED_BONES);
	}

	private void clearPathIfOurs()
	{
		this.itemsQuery = null;
		this.shownItems = null;
		if (this.currentDests.isEmpty())
		{
			return;
		}
		this.currentDests.clear();
		shortestPath.clearPath();
	}

	/**
	 * Paths for this clue. A path for something else than the one shown clears the old one first, so it isn't left up
	 * while Shortest Path is asked which items it finds.
	 * A new target for the same clue, like the drawers once the key is carried, is sent without a clear.
	 */
	private void pathFor(Object owner, Set<WorldPoint> targets, List<Set<Integer>> requiredItems)
	{
		if (clearsFirst(owner, this.pathOwner, this.currentDests))
		{
			clearPathIfOurs();
		}
		this.pathOwner = owner;
		pathTo(targets, requiredItems);
	}

	/** Whether a path for this owner clears the one shown first: one is shown, and it's for something else. */
	static boolean clearsFirst(Object owner, Object shownOwner, Set<WorldPoint> shownTargets)
	{
		return !shownTargets.isEmpty() && owner != shownOwner;
	}

	/**
	 * Paths to the closest target with all required items, visiting a bank when necessary. When a group holds
	 * several items, Shortest Path is first asked which groups it finds (see {@link #onPluginMessage}).
	 */
	public void pathTo(Set<WorldPoint> targets, List<Set<Integer>> requiredItems)
	{
		if (client.getLocalPlayer() == null || targets == null || targets.isEmpty())
		{
			return;
		}

		this.currentDests = new HashSet<>(targets);
		this.currentRequiredItems = List.copyOf(requiredItems);
		this.shownItems = null;
		this.itemsQuery = null;
		showPath();
	}

	private void showPath()
	{
		if (this.currentRequiredItems.stream().anyMatch(group -> group.size() > 1 && !group.equals(SPADES)))
		{
			// The query searches with the settings the path will have
			shortestPath.applySettings(ClueDestinations.requiresWilderness(this.currentDests));
			this.itemsQueryRetries = 0;
			askWhichItemsAreFound();
		}
		else
		{
			sendPath(this.currentRequiredItems);
		}
	}

	/**
	 * Shows the path to the current targets, with these items required there.
	 */
	private void sendPath(List<Set<Integer>> requiredItems)
	{
		if (client.getLocalPlayer() == null)
		{
			return;
		}

		this.shownItems = requiredItems;
		shortestPath.requestPath(client.getLocalPlayer().getWorldLocation(), Set.copyOf(this.currentDests), requiredItems,
			ClueDestinations.requiresWilderness(this.currentDests));
	}

	/**
	 * Asks Shortest Path, without showing a path, which required item groups it finds in the inventory, worn
	 * items or bank. It answers with a "result" message.
	 */
	private void askWhichItemsAreFound()
	{
		if (client.getLocalPlayer() == null)
		{
			this.itemsQuery = null;
			return;
		}

		this.itemsQuery = "shortestclue-items-" + (++this.itemsQueryCount);
		this.itemsQueryTicks = 0;
		this.bankChanged = false;
		shortestPath.query(this.itemsQuery, client.getLocalPlayer().getWorldLocation(), Set.copyOf(this.currentDests),
			this.currentRequiredItems);
	}

	@Subscribe
	public void onPluginMessage(PluginMessage event)
	{
		if (!ShortestPathClient.isQueryResult(event))
		{
			return;
		}
		Map<String, Object> data = event.getData();
		if (this.itemsQuery == null || data == null || !this.itemsQuery.equals(data.get("id")))
		{
			return;
		}

		// A new Shortest Path path cancels the queries still waiting
		if ("CANCELLED".equals(data.get("reason")) && this.itemsQueryRetries++ < ITEMS_QUERY_RETRIES)
		{
			askWhichItemsAreFound();
			return;
		}

		this.itemsQuery = null;
		Object missing = data.get("missingItems");
		List<Set<Integer>> items = oneItemOfMissingGroups(this.currentRequiredItems,
			missing instanceof Collection ? (Collection<?>) missing : List.of());
		if (!items.equals(this.shownItems))
		{
			sendPath(items);
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		// Asked about again on the next tick when a group was cut to one item, so at most once a tick
		if (event.getContainerId() == InventoryID.BANK)
		{
			this.bankChanged = true;
		}
	}

	/**
	 * The required items with each group Shortest Path found nowhere cut to one item, its lowest id (e.g. "Rune
	 * helm (h1)" for any heraldic rune helm), so Shortest Path's "Not found in inventory or bank" text names one
	 * item instead of every variant. The route stays the same: with an item found nowhere, Shortest Path paths
	 * straight to the target.
	 *
	 * @param missing the groups Shortest Path found nowhere, each a collection of item ids
	 */
	static List<Set<Integer>> oneItemOfMissingGroups(List<Set<Integer>> groups, Collection<?> missing)
	{
		Set<Set<Integer>> missingGroups = new HashSet<>();
		for (Object group : missing)
		{
			if (group instanceof Collection)
			{
				Set<Integer> ids = new HashSet<>();
				for (Object id : (Collection<?>) group)
				{
					if (id instanceof Integer)
					{
						ids.add((Integer) id);
					}
				}
				missingGroups.add(ids);
			}
		}

		List<Set<Integer>> items = new ArrayList<>();
		for (Set<Integer> group : groups)
		{
			items.add(!group.isEmpty() && missingGroups.contains(group) ? Set.of(Collections.min(group)) : group);
		}
		return items;
	}

	/**
	 * Whether the player wears or carries any of these items, as RuneLite's clue plugin last saw them.
	 */
	boolean hasAny(Set<Integer> itemIds)
	{
		return containsAny(clueScrollPlugin().getEquippedItems(), itemIds)
			|| containsAny(clueScrollPlugin().getInventoryItems(), itemIds);
	}

	private static boolean containsAny(Item[] items, Set<Integer> itemIds)
	{
		if (items == null)
		{
			return false;
		}
		for (Item item : items)
		{
			if (itemIds.contains(item.getId()))
			{
				return true;
			}
		}
		return false;
	}

	public Set<WorldPoint> computeDestinations(ClueScroll clue)
	{
		Set<WorldPoint> newDests = ClueDestinations.forClue(clue, clueScrollPlugin());
		if (clue instanceof CrypticClue && newDests.isEmpty())
		{
			String text = ((CrypticClue)clue).getText();
			if (BARBARIAN_SPIRIT_STEP.equals(text))
			{
				// Bones first; once they are in the inventory, the pyre sites, where the spirit appears when they burn
				newDests.addAll(hasAny(MANGLED_BONES) || barbarianSpiritUp() ? PYRE_SITES : MANGLED_BONES_BARBARIANS);
			}
			else
			{
				newDests.addAll(KILL_LOCATIONS.getOrDefault(text, Set.of()));
			}
		}
		return newDests;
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
