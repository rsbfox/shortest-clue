package com.shortestclue;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import org.junit.Test;

/**
 * An emote clue's items waiting in its STASH unit: the path goes to the unit first, unless the player already wears
 * and carries all of them.
 */
public class TakeOutFirstTest
{
	private static final String HAT_AND_CAPE = "Cheer at Iffie Nitter. Equip a chef hat and a red cape.";
	private static final int HAT = ItemID.CHEFS_HAT;
	private static final int CAPE = ItemID.RED_CAPE;

	private static List<Set<Integer>> missing(int... carried)
	{
		Set<Integer> items = Arrays.stream(carried).boxed().collect(Collectors.toSet());
		return ClueItems.missing(ClueItems.sets(EmoteClue.forText(HAT_AND_CAPE)), items, Set.of());
	}

	@Test
	public void aFilledUnitIsVisitedFirst()
	{
		assertTrue(ShortestCluePlugin.takeOutFirst(true, missing()));
	}

	@Test
	public void aFilledUnitIsVisitedFirstWhenOnlySomeItemsAreCarried()
	{
		assertTrue(ShortestCluePlugin.takeOutFirst(true, missing(HAT)));
	}

	@Test
	public void carryingEveryItemGoesStraightToTheEmoteSpot()
	{
		// A second set, or a search that wasn't noticed: the unit still counts as filled
		assertFalse(ShortestCluePlugin.takeOutFirst(true, missing(HAT, CAPE)));
	}

	@Test
	public void aUnitNotKnownToBeFilledIsNotVisited()
	{
		assertFalse(ShortestCluePlugin.takeOutFirst(false, missing()));
	}
}
