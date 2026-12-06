package com.shortestclue;

import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;

/**
 * Clue steps whose chest or drawers need a key that an NPC drops, keyed by the clue text. Until the key
 * is in the inventory, the path goes to the NPC first. The key and the NPC's tile come from
 * the game cache's clue helper table for key steps, except the chickens' tiles and the Barbarian Outpost's.
 * When a step lists several tiles, Shortest Path goes to the quickest one.
 */
final class KeySteps
{
	/** The King Black Dragon, for his step's key: only reachable through the Wilderness, like the step itself. */
	static final WorldPoint KING_BLACK_DRAGON = new WorldPoint(2273, 4695, 0);

	/**
	 * Any chicken drops the Seers' Village step's key, so the chicken spots from the OSRS Wiki that are near a
	 * medium clue step or a teleport (one spawn tile each); the path takes the quickest one.
	 */
	private static final WorldPoint[] CHICKENS = {
		new WorldPoint(2649, 3441, 0), // Ranging Guild entrance (the game cache's tile)
		new WorldPoint(2512, 3862, 0), // Miscellania Castle courtyard
		new WorldPoint(2818, 3559, 0), // West of the Warriors' Guild
		new WorldPoint(2691, 3273, 0), // Between Ardougne and Witchaven
		new WorldPoint(2680, 3664, 0), // Rellekka
		new WorldPoint(1254, 3690, 0), // Gordon and Mary's farm
		new WorldPoint(2788, 3061, 0), // Tai Bwo Wannai
		new WorldPoint(3230, 3298, 0), // Lumbridge East Farm
		new WorldPoint(3174, 3297, 0), // Lumbridge West Farm
		new WorldPoint(1669, 3637, 0), // South of Kourend Castle
		new WorldPoint(2966, 3346, 0), // White Knights' Castle courtyard
		new WorldPoint(3018, 3289, 0), // South Falador Farm
		new WorldPoint(2736, 3562, 0), // Sinclair Mansion
		new WorldPoint(2554, 3563, 0), // Barbarian Agility Course
		new WorldPoint(3197, 3353, 0), // Champions' Guild
		new WorldPoint(3109, 9569, 0), // Wizards' Tower basement
		new WorldPoint(1653, 3067, 0), // South-west Outer Fortis
		new WorldPoint(1398, 2895, 3), // Aldarin windmill, top floor
		new WorldPoint(1242, 3136, 0)  // Tal Teklan
	};

	/** Any chicken drops this step's key, so its spots aren't marked on the world map. */
	static final KeyStep CHICKEN_KEY_STEP = new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE004_KEY, CHICKENS);

	static final Map<String, KeyStep> STEPS = Map.ofEntries(
		// Guard, East Ardougne
		Map.entry("In a town where thieves steal from stalls, search for some drawers in the upstairs of a house near the bank.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE003_KEY, new WorldPoint(2661, 3306, 0))),
		// Barbarian, Barbarian Village (the game cache's tile) or Barbarian Outpost (a spawn tile from the OSRS Wiki)
		Map.entry("The dead, red dragon watches over this chest. He must really dig the view.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE011_KEY, new WorldPoint(3082, 3419, 0), new WorldPoint(2549, 3566, 0))),
		// Man
		Map.entry("In a town where wizards are known to gather, search upstairs in a large house to the north.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE005_KEY, new WorldPoint(2594, 3105, 0))),
		// Wizard, Wizards' Tower
		Map.entry("Probably filled with wizards socks.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE014_KEY, new WorldPoint(3109, 3164, 0))),
		// Guard dog, Handelmort Mansion
		Map.entry("In a town where the guards are armed with maces, search the upstairs rooms of the Public House.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE002_KEY, new WorldPoint(2635, 3313, 0))),
		// Market Guard, Rellekka
		Map.entry("Go to this building to be illuminated, and check the drawers while you are there.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE012_KEY, new WorldPoint(2643, 3677, 0))),
		// Penda, Toad and Chicken in Burthorpe
		Map.entry("Go to the village being attacked by trolls, search the drawers in one of the houses.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE008_KEY, new WorldPoint(2909, 3539, 0))),
		// Pirate, Brimhaven
		Map.entry("Search the upstairs drawers of a house in a village where pirates are known to have a good time.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE007_KEY, new WorldPoint(2794, 3185, 0))),
		// Chicken, anywhere
		Map.entry("In a town where everyone has perfect vision, seek some locked drawers in a house that sits opposite a workshop.",
			CHICKEN_KEY_STEP),
		// Hill Giant
		Map.entry("A graceful man of many colours, his crates must be full of many delights.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE017_KEY, new WorldPoint(1444, 3613, 0))),
		// Monk, Ardougne Monastery
		Map.entry("You'll need to look for a town with a central fountain. Look for a locked chest in the town's chapel.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE001_KEY, new WorldPoint(2615, 3209, 0))),
		// King Black Dragon
		Map.entry("Scattered coins and gems fill the floor. The chest you seek is in the north east.",
			new KeyStep(ItemID.TRAIL_ELITE_RIDDLE_KEY32, KING_BLACK_DRAGON))
	);

	static final class KeyStep
	{
		final int keyItemId;
		final Set<WorldPoint> npcLocations;

		KeyStep(int keyItemId, WorldPoint... npcLocations)
		{
			this.keyItemId = keyItemId;
			this.npcLocations = Set.of(npcLocations);
		}
	}

	private KeySteps()
	{
	}

	/**
	 * The clue's key step while its key isn't carried yet, else null.
	 */
	static KeyStep current(ClueScroll clue, Set<Integer> carried)
	{
		if (!(clue instanceof CrypticClue))
		{
			return null;
		}
		KeyStep keyStep = STEPS.get(((CrypticClue) clue).getText());
		return keyStep != null && !carried.contains(keyStep.keyItemId) ? keyStep : null;
	}
}
