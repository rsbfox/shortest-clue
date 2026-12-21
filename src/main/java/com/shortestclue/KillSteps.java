package com.shortestclue;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.SkillChallengeClue;

/**
 * Clue steps done by killing a monster, keyed by the clue's text or Sherlock's challenge. Most have no location in RuneLite.
 *
 * <p>Places are the spawns listed on each monster's OSRS Wiki page, one tile per group of spawns; areas only open on a
 * Slayer task or during a quest are left out. NPCs are the ones the game counts, from its clue helper table 20 (cache
 * 2777); Sherlock's aren't in it, so theirs are from the wiki. Items are those the wiki says the kill can't be done without.
 */
final class KillSteps
{
	static final class KillStep
	{
		final Set<WorldPoint> places;
		final Set<Integer> npcIds;
		/** Any one item of each group. */
		final List<Set<Integer>> items;

		@SafeVarargs
		private KillStep(Set<WorldPoint> places, Set<Integer> npcIds, Set<Integer>... items)
		{
			this.places = places;
			this.npcIds = npcIds;
			this.items = List.of(items);
		}
	}

	static final Map<String, KillStep> STEPS = Map.ofEntries(
		// Aberrant spectre (Wiki: Aberrant spectre). The deviant ones in the Catacombs of Kourend also count, but
		// have about twice the health.
		Map.entry("You'll have to plug your nose if you use this source of herbs.", new KillStep(Set.of(
			new WorldPoint(3428, 3543, 1) // Slayer Tower
		), Set.of(7279, 7403, 2, 3, 4, 5, 6, 7, 7402), anyOf(ItemID.SLAYER_NOSEPEG, ItemID.SLAYER_HELM))),
		// Ankou (Wiki: Ankou)
		Map.entry("Ghostly bones.", new KillStep(Set.of(
			new WorldPoint(1643, 9996, 0), // Catacombs of Kourend
			new WorldPoint(2977, 3748, 0), // The Forgotten Cemetery
			new WorldPoint(2322, 5227, 0) // Stronghold of Security: Sepulchre of Death
		), Set.of(7257, 7296, 2514, 2515, 2516, 2517, 2518, 2519, 6608, 7864))),
		// Waterfiend (Wiki: Waterfiend)
		Map.entry("Let's hope you don't meet a watery death when you encounter this fiend.", new KillStep(Set.of(
			new WorldPoint(1752, 5351, 0), // Ancient Cavern
			new WorldPoint(3187, 12451, 0) // Iorwerth Dungeon
		), Set.of(2916, 2917))),
		// Basilisk (Wiki: Basilisk, Basilisk Knight)
		Map.entry("Reflection is the weakness for these eyes of evil.", new KillStep(Set.of(
			new WorldPoint(2742, 10008, 0) // Fremennik Slayer Dungeon
		), Set.of(9282, 9283, 9284, 9285, 9286, 9287, 9288, 9293, 9294, 9295, 9296, 9297, 417, 418),
			anyOf(ItemID.SLAYER_MIRROR_SHIELD, ItemID.V_SHIELD))),
		// Rock crab (Wiki: Rock Crab)
		Map.entry("You might have to turn over a few stones to progress.", new KillStep(Set.of(
			new WorldPoint(2687, 3724, 0), // North of Rellekka
			new WorldPoint(2521, 3756, 0), // Waterbirth Island
			new WorldPoint(2531, 3721, 0), // Waterbirth Island
			new WorldPoint(1204, 3557, 0) // West of Mount Quidamortem
		), Set.of(100, 102))),
		// Bloodveld (Wiki: Bloodveld, Mutated Bloodveld)
		Map.entry("You'll get licked.", new KillStep(Set.of(
			new WorldPoint(3417, 3565, 1), // Slayer Tower
			new WorldPoint(1678, 10073, 0), // Catacombs of Kourend
			new WorldPoint(3239, 12433, 0) // Iorwerth Dungeon
		), Set.of(3138, 7276, 9610, 9611, 484, 485, 486, 487))),
		// Aviansie (Wiki: Aviansie)
		Map.entry("You will have to fly high where a sword cannot help you.", new KillStep(Set.of(
			new WorldPoint(2855, 5283, 2) // God Wars Dungeon
		), Set.of(3169, 3170, 3171, 3172, 3173, 3174, 3175, 3176, 3177, 3178, 3179, 3180, 3181, 3182, 3183))),
		// Green or brutal green dragon (Wiki: Green dragon, Brutal green dragon)
		Map.entry("Mix yellow with blue and add heat, make sure you bring protection.", new KillStep(Set.of(
			new WorldPoint(3339, 3694, 0), // East of the Bone Yard
			new WorldPoint(2982, 3618, 0), // West of the Dark Warriors' Fortress
			new WorldPoint(3140, 3700, 0), // North of the Graveyard of Shadows
			new WorldPoint(3078, 3810, 0), // South of the Lava Maze
			new WorldPoint(3107, 3812, 0), // South of the Lava Maze
			new WorldPoint(1939, 8991, 1), // Myths' Guild basement
			new WorldPoint(1771, 5340, 0) // Ancient Cavern
		), Set.of(7868, 7869, 7870, 260, 261, 262, 263, 264, 2918))),
		// Crocodile (Wiki: Crocodile)
		Map.entry("In a while...", new KillStep(Set.of(
			new WorldPoint(3364, 2937, 0), // West of Nardah
			new WorldPoint(3301, 2920, 0), // Along the River Elid
			new WorldPoint(3268, 2854, 0), // Along the River Elid
			new WorldPoint(3190, 2825, 0), // Near the Ruins of Unkah
			new WorldPoint(3421, 2772, 0) // Near the Ruins of Ullek
		), Set.of(4184))),
		// Hellhound (Wiki: Hellhound). Those in the God Wars Dungeon don't count for the clue.
		Map.entry("A demon's best friend holds the next step of this clue.", new KillStep(Set.of(
			new WorldPoint(2740, 9688, 0), // Witchaven Dungeon
			new WorldPoint(2861, 9837, 0), // Taverley Dungeon
			new WorldPoint(1643, 10063, 0) // Catacombs of Kourend
		), Set.of(5862, 7256, 7877, 104, 105))),
		// Frost nagua (Wiki: Frost Nagua)
		Map.entry("Banish a chilling spirit.", new KillStep(Set.of(
			new WorldPoint(1638, 9630, 0) // Ruins of Tapoyauik
		), Set.of(13788))),
		// Earthen nagua (Wiki: Earthen Nagua)
		Map.entry("Crush the spirited earth.", new KillStep(Set.of(
			new WorldPoint(1291, 9415, 1), // Tonali Cavern
			new WorldPoint(1333, 9378, 0) // Tonali Cavern
		), Set.of(14420, 14421))),
		// Shellbane gryphon: RuneLite has its place
		Map.entry("Their bane awaits, but don't be going in there without permission.", new KillStep(
			Set.of(), Set.of(14860))),
		// Sherlock: dust devil (Wiki: Dust devil)
		Map.entry("slay a dust devil.", new KillStep(Set.of(
			new WorldPoint(1713, 10013, 0), // Catacombs of Kourend
			new WorldPoint(1716, 10033, 0), // Catacombs of Kourend
			new WorldPoint(3218, 9365, 0) // Smoke Dungeon
		), Set.of(423, 7249, 11238), anyOf(ItemID.SLAYER_FACEMASK, ItemID.SLAYER_HELM))),
		// Sherlock: nechryael (Wiki: Nechryael)
		Map.entry("slay a nechryael in the slayer tower.", new KillStep(Set.of(
			new WorldPoint(3439, 3570, 2) // Slayer Tower
		), Set.of(8, 11))),
		// Sherlock: spiritual mage (Wiki: Spiritual mage). In the God Wars Dungeon only Saradomin's by the rope down:
		// any god's mage counts, and the others are farther in.
		Map.entry("kill the spiritual, magic and godly whilst representing their own god.", new KillStep(Set.of(
			new WorldPoint(2887, 5311, 2) // God Wars Dungeon: Saradomin
		), Set.of(2212, 2244, 3161, 3168, 11292))),
		// Sherlock: fiyr shade (Wiki: Fiyr Shade)
		Map.entry("kill a fiyr shade inside mort'tons shade catacombs.", new KillStep(Set.of(
			new WorldPoint(3463, 9709, 0) // Shade Catacombs
		), Set.of(1285, 1286),
			// A silver or gold shade key opens the way to them
			anyOf(ItemID.SHADEKEY_SILVER_BLOODRED, ItemID.SHADEKEY_SILVER_BROWN, ItemID.SHADEKEY_SILVER_CRIMSON,
				ItemID.SHADEKEY_SILVER_BLACK, ItemID.SHADEKEY_SILVER_PURPLE, ItemID.SHADEKEY_GOLD_BLOODRED,
				ItemID.SHADEKEY_GOLD_BROWN, ItemID.SHADEKEY_GOLD_CRIMSON, ItemID.SHADEKEY_GOLD_BLACK,
				ItemID.SHADEKEY_GOLD_PURPLE))),
		// Sherlock: lizardman shaman (Wiki: Lizardman shaman)
		Map.entry("kill a lizardman shaman.", new KillStep(Set.of(
			new WorldPoint(1424, 3700, 0), // Lizardman Canyon
			new WorldPoint(1290, 10098, 0) // Lizardman Temple
		), Set.of(6766, 6767, 7744, 7745, 8565)))
	);

	/**
	 * The ferocious barbarian spirit step: kill a barbarian in the Ancient Cavern for mangled bones, then burn
	 * them on a pyre ship, where the spirit appears.
	 */
	static final String BARBARIAN_SPIRIT_STEP = "Surround my bones in fire, ontop the wooden pyre. Finally lay me to rest, before my one last test.";

	/** The pyre sites by Otto's Grotto (Wiki: Funeral pyre (Barbarian)). */
	private static final Set<WorldPoint> PYRE_SITES = Set.of(
		new WorldPoint(2519, 3519, 0),
		new WorldPoint(2507, 3518, 0),
		new WorldPoint(2503, 3499, 0)
	);

	/** The ferocious barbarian spirit (the game cache's clue helper table 20, row 822). */
	private static final Set<Integer> BARBARIAN_SPIRIT_NPCS = Set.of(5566);

	// Wiki: Barbarian Training (a pyre ship needs any woodcutting axe, logs and a tinderbox), Axe
	private static final Set<Integer> AXES =
			anyOf(ItemID.BRONZE_AXE, ItemID.IRON_AXE, ItemID.STEEL_AXE, ItemID.BLACK_AXE, ItemID.MITHRIL_AXE,
				ItemID.ADAMANT_AXE, ItemID.RUNE_AXE, ItemID.DRAGON_AXE, ItemID.CRYSTAL_AXE,
				ItemID.BRONZE_AXE_2H, ItemID.IRON_AXE_2H, ItemID.STEEL_AXE_2H, ItemID.BLACK_AXE_2H, ItemID.MITHRIL_AXE_2H,
				ItemID.ADAMANT_AXE_2H, ItemID.RUNE_AXE_2H, ItemID.DRAGON_AXE_2H, ItemID.CRYSTAL_AXE_2H,
				ItemID.ANMA_AXE, ItemID.TRAIL_GILDED_AXE, ItemID.INFERNAL_AXE, ItemID._3A_AXE, ItemID._3A_AXE_2H);
	private static final Set<Integer> LOGS =
			anyOf(ItemID.LOGS, ItemID.ACHEY_TREE_LOGS, ItemID.OAK_LOGS, ItemID.WILLOW_LOGS, ItemID.TEAK_LOGS,
				ItemID.ARCTIC_PINE_LOG, ItemID.MAPLE_LOGS, ItemID.MAHOGANY_LOGS, ItemID.YEW_LOGS, ItemID.CAMPHOR_LOGS,
				ItemID.MAGIC_LOGS, ItemID.IRONWOOD_LOGS, ItemID.REDWOOD_LOGS, ItemID.ROSEWOOD_LOGS);
	private static final Set<Integer> TINDERBOX = anyOf(ItemID.TINDERBOX);

	/** The barbarians that drop the mangled bones (Wiki: Confused barbarian, Lost barbarian). */
	static final KillStep GET_BONES = new KillStep(Set.of(
		new WorldPoint(1767, 5345, 0), // Confused barbarian, Ancient Cavern
		new WorldPoint(1761, 5322, 0) // Lost barbarian, Ancient Cavern
	), Set.of(2920, 2921), AXES, LOGS, TINDERBOX);
	static final KillStep BURN_BONES = new KillStep(PYRE_SITES, BARBARIAN_SPIRIT_NPCS, AXES, LOGS, TINDERBOX);
	static final KillStep KILL_SPIRIT = new KillStep(PYRE_SITES, BARBARIAN_SPIRIT_NPCS);

	/**
	 * Game ticks (3 minutes) the path stays at the pyre after the mangled bones leave the inventory: burning them
	 * takes the bones and the logs, and the spirit disappears if not killed within about 3 minutes, after which new
	 * bones are needed (Wiki: Ferocious barbarian spirit).
	 */
	static final int BARBARIAN_SPIRIT_TICKS = 300;

	/** Game ticks left at the pyre since the mangled bones were last carried; 0 off the barbarian spirit step. */
	private int barbarianSpiritTicksLeft;

	/** What the clue needs killed now, or null. Called once a game tick, as it counts the spirit's time. */
	KillStep current(ClueScroll clue, Set<Integer> carried)
	{
		String text = text(clue);
		if (!BARBARIAN_SPIRIT_STEP.equals(text))
		{
			barbarianSpiritTicksLeft = 0;
			return STEPS.get(text);
		}
		if (carried.contains(ItemID.BRUT_BARBARIAN_BONES_BAD))
		{
			barbarianSpiritTicksLeft = BARBARIAN_SPIRIT_TICKS;
			return BURN_BONES;
		}
		if (barbarianSpiritTicksLeft > 0)
		{
			barbarianSpiritTicksLeft--;
			return KILL_SPIRIT;
		}
		return GET_BONES;
	}

	private static String text(ClueScroll clue)
	{
		if (clue instanceof CrypticClue)
		{
			return ((CrypticClue) clue).getText();
		}
		// Once the challenge is completed, it's back to Sherlock
		return clue instanceof SkillChallengeClue && !((SkillChallengeClue) clue).isChallengeCompleted()
			? ((SkillChallengeClue) clue).getRawChallenge() : "";
	}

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
}
