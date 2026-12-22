package com.shortestclue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperature;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperatureChange;

/**
 * Where to feel a hot/cold clue's strange device next. For each place the player could feel it, every dig spot still
 * possible is taken in turn as the answer: it gives a reading there (a temperature, and warmer, colder or the same as
 * the last reading), and RuneLite's solver would then keep the spots that fit that reading. The place chosen rules out
 * the most for the time it takes to get there and feel.
 */
final class HotColdPlanner
{
	/**
	 * The ticks a reading takes besides getting there: feeling the device, deciding where to go next and healing its
	 * damage now and then.
	 */
	static final int READING_TICKS = 4;

	/** The Wilderness above ground, where all its hot/cold spots are: the same box as Shortest Path's. */
	private static final WorldArea WILDERNESS = new WorldArea(2944, 3525, 448, 448, 0);

	private HotColdPlanner()
	{
	}

	/**
	 * The tile to feel the device on next: the one with the most halvings of the spots left for each tick it takes.
	 * Halvings, not spots, because going from 40 spots to 20 is worth as much as from 4 to 2: each brings the last spot
	 * one halving closer. Null when only one spot is left or no tile tells the spots apart: then it's time to dig.
	 *
	 * @param remaining the dig spots still possible
	 * @param likely    those of them that are the answer as often as each other; the rest hardly ever are
	 * @param last      where the device was last felt, or null before the first reading
	 * @param places    the tiles the player could feel it on, with the ticks to get to each
	 */
	@Nullable
	static WorldPoint feelAt(Collection<HotColdLocation> remaining, Collection<HotColdLocation> likely,
		@Nullable WorldPoint last, Map<WorldPoint, Double> places, Set<HotColdTemperature> temperatures)
	{
		// Into the Wilderness only when every spot left is there
		boolean wildernessOk = remaining.stream().allMatch(spot -> inWilderness(spot.getWorldPoint()));
		double all = log2(remaining.size());
		List<Map.Entry<WorldPoint, Double>> nearestFirst = new ArrayList<>(places.entrySet());
		nearestFirst.sort(Map.Entry.comparingByValue());
		WorldPoint best = null;
		// More than nothing, so a reading that tells nothing (or, rounded, next to nothing) isn't worth stopping for
		double bestRate = 1e-6;
		for (Map.Entry<WorldPoint, Double> place : nearestFirst)
		{
			WorldPoint tile = place.getKey();
			double ticks = place.getValue() + READING_TICKS;
			if (all / ticks <= bestRate)
			{
				// Even a reading leaving one spot wouldn't make up for the way to this tile, nor to any after it
				break;
			}
			// Felt on the last tile again, the device says the same
			if (tile.equals(last) || !wildernessOk && inWilderness(tile))
			{
				continue;
			}
			double halvings = all - log2Left(remaining, likely, last, tile, temperatures);
			if (halvings / ticks > bestRate)
			{
				best = tile;
				bestRate = halvings / ticks;
			}
		}
		return best;
	}

	private static double log2(int count)
	{
		return Math.log(Math.max(1, count)) / Math.log(2);
	}

	/** The spots a reading at this tile is expected to leave, as a power of 2, each likely spot being the answer as often. */
	private static double log2Left(Collection<HotColdLocation> remaining, Collection<HotColdLocation> likely,
		@Nullable WorldPoint last, WorldPoint at, Set<HotColdTemperature> temperatures)
	{
		Map<List<Object>, Double> left = new HashMap<>();
		double total = 0;
		for (HotColdLocation answer : likely)
		{
			HotColdTemperature temperature = temperatureAt(temperatures, answer, at);
			HotColdTemperatureChange change = change(answer, at, last);
			total += left.computeIfAbsent(Arrays.asList(temperature, change),
				reading -> log2(keep(remaining, at, last, temperature, change).size()));
		}
		return total / likely.size();
	}

	/**
	 * The spots RuneLite's solver keeps after this reading at this tile: those with any of their dig area in the
	 * temperature's range, that got warmer or colder the same way. It can't be asked, as it drops the others for good.
	 */
	static List<HotColdLocation> keep(Collection<HotColdLocation> spots, WorldPoint at, @Nullable WorldPoint last,
		@Nullable HotColdTemperature temperature, @Nullable HotColdTemperatureChange change)
	{
		return spots.stream().filter(spot ->
		{
			int distance = spot.getWorldPoint().distanceTo2D(at);
			int digRadius = spot.getRect().width / 2;
			return temperature != null && distance - digRadius <= temperature.getMaxDistance()
				&& distance + digRadius > temperature.getMinDistance() && change == change(spot, at, last);
		}).collect(Collectors.toList());
	}

	/** The temperature the device reads at this tile for this spot, or null when out of every range. */
	@Nullable
	static HotColdTemperature temperatureAt(Set<HotColdTemperature> temperatures, HotColdLocation spot, WorldPoint at)
	{
		int distance = spot.getWorldPoint().distanceTo2D(at);
		return temperatures.stream()
			.filter(temperature -> distance >= temperature.getMinDistance() && distance <= temperature.getMaxDistance())
			.findFirst().orElse(null);
	}

	/** Warmer, colder or the same, for this spot, felt at a tile after the last one; null for the first reading. */
	@Nullable
	static HotColdTemperatureChange change(HotColdLocation spot, WorldPoint at, @Nullable WorldPoint last)
	{
		if (last == null)
		{
			return null;
		}
		int further = spot.getWorldPoint().distanceTo2D(at) - spot.getWorldPoint().distanceTo2D(last);
		return further < 0 ? HotColdTemperatureChange.WARMER
			: further > 0 ? HotColdTemperatureChange.COLDER : HotColdTemperatureChange.SAME;
	}

	static boolean inWilderness(WorldPoint tile)
	{
		return WILDERNESS.contains2D(tile);
	}

	/** The spots outside the Wilderness, or all of them when every one is in it: only then is going there worth it. */
	static Collection<HotColdLocation> outsideWildernessFirst(Collection<HotColdLocation> spots)
	{
		List<HotColdLocation> outside = spots.stream()
			.filter(spot -> !inWilderness(spot.getWorldPoint()))
			.collect(Collectors.toList());
		return outside.isEmpty() ? spots : outside;
	}
}
