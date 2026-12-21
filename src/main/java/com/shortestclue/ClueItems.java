package com.shortestclue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.FaloTheBardClue;
import net.runelite.client.plugins.cluescrolls.clues.SkillChallengeClue;

/**
 * The items RuneLite's clue plugin accepts for each clue, from {@code clue-items.tsv}. RuneLite can say whether an
 * item will do, but not which items do.
 *
 * <p>A row is a clue's text, then the ids of the items that will do, with | between them.
 */
final class ClueItems
{
	private static final Map<String, Set<Integer>> ITEMS = load();

	private ClueItems()
	{
	}

	/** The item Falo or Charlie asks for, as the ids of every version that will do, or null for other clues. */
	static Set<Integer> forClue(ClueScroll clue)
	{
		return ITEMS.get(text(clue));
	}

	private static String text(ClueScroll clue)
	{
		if (clue instanceof FaloTheBardClue)
		{
			return ((FaloTheBardClue) clue).getText();
		}
		// Charlie's challenges; Sherlock's aren't in the file
		return clue instanceof SkillChallengeClue ? ((SkillChallengeClue) clue).getRawChallenge() : null;
	}

	private static Map<String, Set<Integer>> load()
	{
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
			Objects.requireNonNull(ClueItems.class.getResourceAsStream("clue-items.tsv")), StandardCharsets.UTF_8)))
		{
			return reader.lines().filter(line -> !line.startsWith("#")).map(line -> line.split("\t"))
				.collect(Collectors.toMap(columns -> columns[0],
					columns -> Arrays.stream(columns[1].split("\\|")).map(Integer::valueOf).collect(Collectors.toSet())));
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}
}
