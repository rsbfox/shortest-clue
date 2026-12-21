package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.FaloTheBardClue;
import net.runelite.client.plugins.cluescrolls.clues.SkillChallengeClue;
import net.runelite.client.plugins.cluescrolls.clues.item.ItemRequirement;
import org.junit.Test;

/**
 * Writes the items RuneLite accepts for each clue to {@code build/clue-items.tsv}, by trying every item id on its
 * requirements, and checks that the plugin's {@code clue-items.tsv} is the same.
 */
public class ClueItemsFileTest
{
	private static final Path WRITTEN = Paths.get("build", "clue-items.tsv");
	private static final Path BUNDLED = Paths.get("src/main/resources/com/shortestclue/clue-items.tsv");

	/** Above the game's highest item id. */
	private static final int ITEM_COUNT = 40000;

	/** Versions of an item the wiki says Falo takes too, and RuneLite doesn't list. */
	private static final Map<Integer, List<Integer>> FALO_TAKES_TOO = Map.of(
		ItemID.DRAGON_SCIMITAR, List.of(ItemID.BH_DRAGON_SCIMITAR_CORRUPTED),
		ItemID.CRYSTAL_BOW, List.of(ItemID.CRYSTAL_BOW_INACTIVE),
		ItemID.BARBASSAULT_PENANCE_FIGHTER_TORSO, List.of(ItemID.BH_BARBASSAULT_PENANCE_FIGHTER_TORSO_CORRUPTED,
			ItemID.BH_BARBASSAULT_PENANCE_FIGHTER_TORSO_CORRUPTED_TROUVER));

	/** The same for emote clues. */
	private static final Map<Integer, List<Integer>> EMOTE_CLUES_TAKE_TOO = Map.ofEntries(
		Map.entry(ItemID.AMULET_OF_GLORY_4, List.of(ItemID.AMULET_OF_GLORY_INF)),
		Map.entry(ItemID.DRAGON_2H_SWORD, List.of(ItemID.BH_DRAGON_2H_SWORD_CORRUPTED)),
		Map.entry(ItemID.DRAGON_AXE, List.of(ItemID.TRAILBLAZER_RELOADED_AXE_NO_INFERNAL)),
		Map.entry(ItemID.DRAGON_BOOTS, List.of(ItemID.BH_DRAGON_BOOTS_CORRUPTED, ItemID.AVERNIC_TREADS_MELEE,
			ItemID.AVERNIC_TREADS_MELEE_RANGED, ItemID.AVERNIC_TREADS_MELEE_MAGIC, ItemID.AVERNIC_TREADS_MAX)),
		Map.entry(ItemID.DRAGON_CHAINBODY, List.of(ItemID.BH_DRAGON_CHAINBODY_CORRUPTED)),
		Map.entry(ItemID.DRAGON_MED_HELM, List.of(ItemID.BH_DRAGON_MED_HELM_CORRUPTED)),
		Map.entry(ItemID.DRAGON_PARRYINGDAGGER, List.of(ItemID.DRAGON_PARRYINGDAGGER_T_TROUVER)),
		Map.entry(ItemID.DRAGON_PLATESKIRT, List.of(ItemID.BH_DRAGON_PLATESKIRT_CORRUPTED)),
		Map.entry(ItemID.DRAGON_SPEAR, List.of(ItemID.BH_DRAGON_SPEAR_CORRUPTED)),
		Map.entry(ItemID.DRAGON_SQ_SHIELD, List.of(ItemID.BH_DRAGON_SQ_SHIELD_CORRUPTED)),
		Map.entry(ItemID.FRIS_KINGLY_HELM, List.of(ItemID.BH_FRIS_KINGLY_HELM_CORRUPTED)),
		Map.entry(ItemID.IBANSTAFF, List.of(ItemID.IBAN_STAFF_ORN, ItemID.IBAN_STAFF_UPGRADED_ORN)),
		Map.entry(ItemID.PIRATE_BANDANNA, List.of(ItemID.PIRATE_BANDANA_EYEPATCH, ItemID.PIRATE_BANDANA_EYEPATCH_RED,
			ItemID.PIRATE_BANDANA_EYEPATCH_BLUE, ItemID.PIRATE_BANDANA_EYEPATCH_BROWN)));

	@Test
	public void theFileHasTheItemsRuneLiteAccepts() throws IOException, ReflectiveOperationException
	{
		List<String> lines = new ArrayList<>();
		lines.add("# Clue\tItems (| any of these, & all of these)");

		Set<Integer> noted = notedItems();
		Set<String> emote = new TreeSet<>();
		for (EmoteClue clue : clues(EmoteClue.class))
		{
			emote.addAll(rows(clue.getText(), noted, EMOTE_CLUES_TAKE_TOO, clue.getItemRequirements()));
		}
		lines.add("# Emote clues\t");
		lines.addAll(emote);

		Set<String> falo = new TreeSet<>();
		for (FaloTheBardClue clue : clues(FaloTheBardClue.class))
		{
			falo.addAll(rows(clue.getText(), noted, FALO_TAKES_TOO, clue.getItemRequirements()));
		}
		lines.add("# Falo the Bard\t");
		lines.addAll(falo);

		Set<String> charlie = new TreeSet<>();
		for (SkillChallengeClue clue : clues(SkillChallengeClue.class))
		{
			// Sherlock's challenges have no item to return with
			if (clue.getReturnItem() != null)
			{
				charlie.addAll(rows(clue.getRawChallenge(), noted, Map.of(), clue.getReturnItem()));
			}
		}
		lines.add("# Charlie the Tramp\t");
		lines.addAll(charlie);

		// GitHub only shows it as a table when every line has the same number of columns
		lines.forEach(line -> assertEquals(line, 2, line.split("\t", -1).length));

		Files.createDirectories(WRITTEN.getParent());
		Files.write(WRITTEN, lines);
		assertEquals("RuneLite's items changed. Update the plugin's with: cp " + WRITTEN + " " + BUNDLED + "\n",
			String.join("\n", lines), String.join("\n", Files.readAllLines(BUNDLED)));
	}

	@Test
	public void anyVersionOfTheItemWillDo()
	{
		assertEquals(List.of(List.of(Set.of(ItemID.DRAGON_SCIMITAR, ItemID.DRAGON_SCIMITAR_ORNAMENT,
			ItemID.BH_DRAGON_SCIMITAR_CORRUPTED))),
			ClueItems.sets(FaloTheBardClue.forText(
				"A blood red weapon, a strong curved sword, found on the island of primate lords.")));
	}

	/** A row for each set of items that meets the requirements; none when they need no items. */
	private static List<String> rows(String clueText, Set<Integer> noted, Map<Integer, List<Integer>> takesToo,
		ItemRequirement... requirements)
	{
		List<String> sets = List.of("");
		for (ItemRequirement requirement : requirements)
		{
			// "Nothing on your head" is met without items
			if (requirement.fulfilledBy(new Item[0]))
			{
				continue;
			}
			Set<List<Set<Integer>>> ways = new LinkedHashSet<>();
			addSets(requirement, candidates(requirement, noted), ways);
			assertFalse("no items found for: " + clueText, ways.isEmpty());
			sets = sets.stream()
				.flatMap(set -> ways.stream().map(way -> (set.isEmpty() ? "" : set + "&") + written(way, takesToo)))
				.collect(Collectors.toList());
		}
		return sets.stream().filter(set -> !set.isEmpty()).map(set -> clueText + "\t" + set).collect(Collectors.toList());
	}

	/** The ids of each group and those that will do too: "1704|1706&1099". */
	private static String written(List<Set<Integer>> groups, Map<Integer, List<Integer>> takesToo)
	{
		List<String> written = new ArrayList<>();
		for (Set<Integer> group : groups)
		{
			Set<Integer> ids = new LinkedHashSet<>(group);
			group.forEach(id -> takesToo.getOrDefault(id, List.of()).forEach(version ->
				assertTrue("RuneLite lists item " + version + " now, so remove it here", ids.add(version))));
			written.add(ids.stream().map(String::valueOf).collect(Collectors.joining("|")));
		}
		return String.join("&", written);
	}

	/** The items that may play a part in meeting the requirement. */
	private static List<Item> candidates(ItemRequirement requirement, Set<Integer> noted)
	{
		List<Item> items = new ArrayList<>();
		for (int id = 0; id < ITEM_COUNT; id++)
		{
			// RuneLite's ranges of items hold the noted copies too, which clues don't accept
			if (requirement.fulfilledBy(id) && !noted.contains(id))
			{
				items.add(new Item(id, 1));
			}
		}
		return items;
	}

	/**
	 * Adds the set these candidates give, then, unless it was found before, those they give without any one of its
	 * groups.
	 */
	private static void addSets(ItemRequirement requirement, List<Item> candidates, Set<List<Set<Integer>>> sets)
	{
		if (!meets(requirement, candidates))
		{
			return;
		}
		List<Set<Integer>> set = oneSet(requirement, candidates);
		if (sets.add(set))
		{
			for (Set<Integer> group : set)
			{
				addSets(requirement, candidates.stream().filter(item -> !group.contains(item.getId()))
					.collect(Collectors.toList()), sets);
			}
		}
	}

	/** The groups of one way to meet the requirement with these candidates. */
	private static List<Set<Integer>> oneSet(ItemRequirement requirement, List<Item> candidates)
	{
		// Keep only the items it can't do without, e.g. one item for "any of these"
		List<Item> picked = new ArrayList<>(candidates);
		for (Item item : candidates)
		{
			picked.remove(item);
			if (!meets(requirement, picked))
			{
				picked.add(item);
			}
		}

		// Each picked item may be swapped for any item that does the same job, e.g. another charge
		List<Set<Integer>> groups = new ArrayList<>();
		for (Item item : picked)
		{
			List<Item> others = new ArrayList<>(picked);
			others.remove(item);
			Set<Integer> group = new LinkedHashSet<>();
			for (Item candidate : candidates)
			{
				others.add(candidate);
				if (meets(requirement, others))
				{
					group.add(candidate.getId());
				}
				others.remove(others.size() - 1);
			}
			groups.add(group);
		}
		return groups;
	}

	private static boolean meets(ItemRequirement requirement, List<Item> items)
	{
		return requirement.fulfilledBy(items.toArray(new Item[0]));
	}

	private static Set<Integer> notedItems() throws IllegalAccessException
	{
		Set<Integer> noted = new HashSet<>();
		for (Field field : ItemID.Cert.class.getFields())
		{
			noted.add(field.getInt(null));
		}
		return noted;
	}

	@SuppressWarnings("unchecked")
	private static <T> List<T> clues(Class<T> type) throws ReflectiveOperationException
	{
		Field clues = type.getDeclaredField("CLUES");
		clues.setAccessible(true);
		return (List<T>) clues.get(null);
	}
}
