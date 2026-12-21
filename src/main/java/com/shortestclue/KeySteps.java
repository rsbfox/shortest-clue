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
 * the game cache's clue helper table for key steps, except where a step says otherwise.
 * When a step lists several tiles, Shortest Path goes to the quickest one.
 */
final class KeySteps
{
	/**
	 * Any chicken drops the Seers' Village step's key. The one by the Ranging Guild is the quickest from nearly
	 * everywhere; the rest are only for the starts named here (one spawn tile each, from the OSRS Wiki).
	 */
	private static final WorldPoint[] CHICKENS = {
		new WorldPoint(2649, 3441, 0), // Ranging Guild entrance (the game cache's tile)
		new WorldPoint(3197, 3353, 0), // Champions' Guild: accounts with few teleports but a Chronicle
		new WorldPoint(3109, 9569, 0), // Wizards' Tower basement: accounts with few teleports
		new WorldPoint(2788, 3061, 0), // Tai Bwo Wannai: after a step there
		new WorldPoint(2968, 3346, 0), // White Knights' Castle courtyard: the diary cape, or after a step there
		new WorldPoint(2554, 3563, 0), // Barbarian Agility Course: after a step there
		new WorldPoint(2512, 3862, 0), // Miscellania Castle courtyard: after a step near there, with few teleports
		new WorldPoint(2680, 3664, 0), // Rellekka: the same
		new WorldPoint(2736, 3562, 0) // Sinclair Mansion: the same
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
		// Guard dog, Handelmort Mansion (the game cache's tile) or McGrubor's Wood (a spawn tile from the OSRS Wiki; the
		// wiki says only the mansion's drop the key, but experienced clue players use the wood's)
		Map.entry("In a town where the guards are armed with maces, search the upstairs rooms of the Public House.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE002_KEY, new WorldPoint(2635, 3313, 0), new WorldPoint(2645, 3488, 0))),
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
		// Hill Giant, anywhere: Giant Pit near Shayzien (the game cache's tile), Edgeville Dungeon or Catacombs of
		// Kourend (spawn tiles from the OSRS Wiki)
		Map.entry("A graceful man of many colours, his crates must be full of many delights.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE017_KEY, new WorldPoint(1444, 3613, 0), new WorldPoint(3099, 9832, 0),
				new WorldPoint(1663, 10063, 0))),
		// Monk, Ardougne Monastery
		Map.entry("You'll need to look for a town with a central fountain. Look for a locked chest in the town's chapel.",
			new KeyStep(ItemID.TRAIL_CLUE_MEDIUM_RIDDLE001_KEY, new WorldPoint(2615, 3209, 0))),
		// King Black Dragon: the tile of the emote step in its lair, which may be reached through the Wilderness
		Map.entry("Scattered coins and gems fill the floor. The chest you seek is in the north east.",
			new KeyStep(ItemID.TRAIL_ELITE_RIDDLE_KEY32, new WorldPoint(2271, 4680, 0)))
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
