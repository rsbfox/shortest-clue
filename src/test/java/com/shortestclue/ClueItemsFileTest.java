package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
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

	/** Items the wiki says Falo accepts and RuneLite doesn't list, by the text of his step. */
	private static final Map<String, List<Integer>> WIKI_ITEMS = Map.of(
		"A blood red weapon, a strong curved sword, found on the island of primate lords.",
		List.of(ItemID.BH_DRAGON_SCIMITAR_CORRUPTED),
		"A bow of elven craft was made, it shimmers bright, but will soon fade.",
		List.of(ItemID.CRYSTAL_BOW_INACTIVE),
		"Penance healers runners and more, obtaining this body often gives much deplore.",
		List.of(ItemID.BH_BARBASSAULT_PENANCE_FIGHTER_TORSO_CORRUPTED,
			ItemID.BH_BARBASSAULT_PENANCE_FIGHTER_TORSO_CORRUPTED_TROUVER));

	@Test
	public void theFileHasTheItemsRuneLiteAccepts() throws IOException, ReflectiveOperationException
	{
		List<String> lines = new ArrayList<>();
		lines.add("# Clue\tItems (| any of these)");

		Set<Integer> noted = notedItems();
		Set<String> falo = new TreeSet<>();
		for (FaloTheBardClue clue : clues(FaloTheBardClue.class))
		{
			assertEquals(clue.getText(), 1, clue.getItemRequirements().length);
			falo.add(clue.getText() + "\t" + group(clue.getItemRequirements()[0], noted) + wikiItems(clue));
		}
		lines.add("# Falo the Bard\t");
		lines.addAll(falo);

		Set<String> charlie = new TreeSet<>();
		for (SkillChallengeClue clue : clues(SkillChallengeClue.class))
		{
			// Sherlock's challenges have no item to return with
			if (clue.getReturnItem() != null)
			{
				charlie.add(clue.getRawChallenge() + "\t" + group(clue.getReturnItem(), noted));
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
		assertEquals(Set.of(ItemID.DRAGON_SCIMITAR, ItemID.DRAGON_SCIMITAR_ORNAMENT, ItemID.BH_DRAGON_SCIMITAR_CORRUPTED),
			ClueItems.forClue(FaloTheBardClue.forText(
				"A blood red weapon, a strong curved sword, found on the island of primate lords.")));
	}

	/** Every item that meets the requirement: "1704|1706". */
	private static String group(ItemRequirement requirement, Set<Integer> noted)
	{
		List<Integer> items = new ArrayList<>();
		for (int id = 0; id < ITEM_COUNT; id++)
		{
			// RuneLite's ranges of items hold the noted copies too, which clues don't accept
			if (requirement.fulfilledBy(id) && !noted.contains(id))
			{
				items.add(id);
			}
		}
		return items.stream().map(String::valueOf).collect(Collectors.joining("|"));
	}

	/** The step's {@link #WIKI_ITEMS}, to add to the end of its row. */
	private static String wikiItems(FaloTheBardClue clue)
	{
		StringBuilder items = new StringBuilder();
		for (int id : WIKI_ITEMS.getOrDefault(clue.getText(), List.of()))
		{
			assertFalse("RuneLite lists item " + id + " now, so remove it from WIKI_ITEMS",
				clue.getItemRequirements()[0].fulfilledBy(id));
			items.append('|').append(id);
		}
		return items.toString();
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
