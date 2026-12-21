package com.shortestclue;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.FaloTheBardClue;
import net.runelite.client.plugins.cluescrolls.clues.SkillChallengeClue;

/**
 * The items RuneLite's clue plugin accepts for each clue, from {@code clue-items.tsv}. RuneLite can say whether an
 * item will do, but not which items do.
 *
 * <p>A row is a clue's text, then the ids of the items needed: {@code 1|2&3} is one of 1 and 2, and 3 too. A clue with
 * several rows needs the items of only one of them.
 */
final class ClueItems
{
	/** The rows by clue text: each a set of items that will do, as groups of which any one item will do. */
	private static final ListMultimap<String, List<Set<Integer>>> SETS = load();

	private ClueItems()
	{
	}

	static List<List<Set<Integer>>> sets(ClueScroll clue)
	{
		return SETS.get(text(clue));
	}

	/**
	 * The item groups not carried yet of the set the player has the most of.
	 *
	 * @param notFound the groups that aren't in the bank either
	 */
	static List<Set<Integer>> missing(List<List<Set<Integer>>> sets, Set<Integer> carried, Set<Set<Integer>> notFound)
	{
		return sets.stream()
			.map(set -> set.stream().filter(group -> Collections.disjoint(group, carried)).collect(Collectors.toList()))
			.min(Comparator.<List<Set<Integer>>>comparingLong(set -> set.stream().filter(notFound::contains).count())
				.thenComparingInt(List::size))
			.orElse(List.of());
	}

	private static String text(ClueScroll clue)
	{
		if (clue instanceof EmoteClue)
		{
			return ((EmoteClue) clue).getText();
		}
		if (clue instanceof FaloTheBardClue)
		{
			return ((FaloTheBardClue) clue).getText();
		}
		// Charlie's challenges; Sherlock's aren't in the file
		return clue instanceof SkillChallengeClue ? ((SkillChallengeClue) clue).getRawChallenge() : null;
	}

	private static ListMultimap<String, List<Set<Integer>>> load()
	{
		ListMultimap<String, List<Set<Integer>>> sets = ArrayListMultimap.create();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
			Objects.requireNonNull(ClueItems.class.getResourceAsStream("clue-items.tsv")), StandardCharsets.UTF_8)))
		{
			reader.lines().filter(line -> !line.startsWith("#")).map(line -> line.split("\t")).forEach(columns ->
				sets.put(columns[0], Arrays.stream(columns[1].split("&"))
					.map(ids -> Arrays.stream(ids.split("\\|")).map(Integer::valueOf).collect(Collectors.toSet()))
					.collect(Collectors.toList())));
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
		return sets;
	}
}
