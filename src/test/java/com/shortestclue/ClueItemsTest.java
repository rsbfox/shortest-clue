package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import org.junit.Test;

public class ClueItemsTest
{
	private static final EmoteClue BARROWS = PathLifecycleTest.emoteClue(STASHUnit.BARROWS_CHEST);
	private static final Set<Integer> VERACS = Set.of(ItemID.BARROWS_VERAC_WEAPON, ItemID.BARROWS_VERAC_HEAD,
		ItemID.BARROWS_VERAC_BODY, ItemID.BARROWS_VERAC_LEGS);

	@Test
	public void theSetThePlayerHasTheMostOfIsAskedFor()
	{
		assertEquals("one for each brother", 6, ClueItems.sets(BARROWS).size());
		List<Set<Integer>> started = ClueItems.missing(ClueItems.sets(BARROWS), Set.of(ItemID.BARROWS_VERAC_WEAPON), Set.of());
		assertEquals(3, started.size());
		assertTrue(started.stream().anyMatch(group -> group.contains(ItemID.BARROWS_VERAC_HEAD)));

		// One that's complete with the bank wins over one that's started
		Set<Set<Integer>> notFound = ClueItems.sets(BARROWS).stream().flatMap(List::stream)
			.filter(group -> Collections.disjoint(group, VERACS)).collect(Collectors.toSet());
		List<Set<Integer>> banked = ClueItems.missing(ClueItems.sets(BARROWS), Set.of(ItemID.BARROWS_DHAROK_WEAPON), notFound);
		assertEquals(4, banked.size());
		assertTrue(banked.stream().allMatch(group -> group.stream().anyMatch(VERACS::contains)));
	}

	@Test
	public void aFullSetNeedsNothing()
	{
		assertEquals(List.of(), ClueItems.missing(ClueItems.sets(BARROWS), VERACS, Set.of()));
	}

	@Test
	public void aClueWithoutItemsNeedsNothing()
	{
		assertEquals(List.of(), ClueItems.sets(CrypticClue.forText("Ghostly bones.")));
		assertEquals(List.of(), ClueItems.sets(null));
		assertEquals(List.of(), ClueItems.missing(List.of(), Set.of(), Set.of()));
	}

	@Test
	public void everyEmoteClueWithAStashUnitHasItems()
	{
		for (STASHUnit unit : STASHUnit.values())
		{
			assertFalse(unit.name(), ClueItems.sets(PathLifecycleTest.emoteClue(unit)).isEmpty());
		}
	}
}
