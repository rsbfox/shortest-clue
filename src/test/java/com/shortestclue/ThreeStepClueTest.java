package com.shortestclue;

import static org.junit.Assert.assertEquals;

import java.util.AbstractMap.SimpleEntry;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.cluescrolls.ClueScrollPlugin;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.ThreeStepCrypticClue;
import org.junit.Test;

public class ThreeStepClueTest
{
	/** Each fragment still to do is a target, at the tile ClueDestinations has for it, and nowhere else. */
	@Test
	public void pathsToTheFragmentsLeftAtTheirUsualTiles()
	{
		CrypticClue ewesey = CrypticClue.forText("This place sure is a mess.");
		CrypticClue vyvin = CrypticClue.forText("Surviving.");
		CrypticClue done = CrypticClue.forText("Shhhh!");
		List<Map.Entry<CrypticClue, Boolean>> steps = List.of(
			new SimpleEntry<>(ewesey, false), new SimpleEntry<>(vyvin, false), new SimpleEntry<>(done, true));
		assertEquals(Set.of(ewesey.getLocation(null), new WorldPoint(2983, 3338, 2)),
			ClueDestinations.forClue(new ThreeStepCrypticClue(steps, "three steps"), new ClueScrollPlugin()));
	}
}
