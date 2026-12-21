package com.shortestclue;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperature;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperatureChange;

/**
 * Where to feel a hot/cold clue's strange device next. For each place the player could feel it, every dig spot still
 * possible is taken in turn as the answer: it gives a reading there (a temperature, and warmer, colder or the same as
 * the last reading), and RuneLite's solver would then keep the spots that fit that reading. The place chosen rules out
 * the most for the time it takes to get there and feel. The rules are RuneLite's own (see {@code HotColdSolver}):
 * a temperature means the spot's centre is that many tiles away (chess-board distance), give or take the spot's dig
 * radius, and warmer or colder compares the spot's distance from here and from the last reading.
 */
public final class HotColdPlanner
{
	private HotColdPlanner()
	{
	}

	/** A reading of the device: where it was felt and the temperature it gave. */
	public static final class Reading
	{
		final WorldPoint at;
		final HotColdTemperature temperature;

		public Reading(WorldPoint at, HotColdTemperature temperature)
		{
			this.at = at;
			this.temperature = temperature;
		}
	}

	/**
	 * The ticks a reading takes besides getting there: feeling the device, deciding where to go next and healing its
	 * damage now and then.
	 */
	static final int READING_TICKS = 4;

	/** A reading halving the spots less than this (about 1% of them) tells nothing worth stopping for. */
	private static final double MIN_HALVINGS = 0.01;

	/**
	 * The tile to feel the device on next: the one with the most halvings of the spots left for each tick it takes.
	 * Halvings, not spots, because going from 40 spots to 20 is worth as much as from 4 to 2: each brings the last spot
	 * one halving closer. Null when only one spot is left or no tile tells the spots apart: then it's time to dig.
	 *
	 * @param remaining the dig spots still possible
	 * @param last      where the device was last felt, or null before the first reading
	 * @param places    the tiles the player could feel it on, with the ticks to get to each
	 * @param readings  the readings so far, to tell which spots fit them best (see {@link #likely})
	 */
	@Nullable
	public static WorldPoint feelAt(Collection<HotColdLocation> remaining, @Nullable WorldPoint last,
		Map<WorldPoint, Double> places, Set<HotColdTemperature> temperatures, List<Reading> readings)
	{
		if (remaining.size() <= 1)
		{
			return null;
		}
		Collection<HotColdLocation> likely = likely(remaining, readings, temperatures);
		// Into the Wilderness only when every spot left is there
		boolean wildernessOk = allInWilderness(remaining);
		double all = log2(remaining.size());
		List<Map.Entry<WorldPoint, Double>> nearestFirst = new ArrayList<>(places.entrySet());
		nearestFirst.sort(Map.Entry.comparingByValue());
		WorldPoint best = null;
		double bestRate = 0;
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
			if (tile.equals(last) || (!wildernessOk && inWilderness(tile)))
			{
				continue;
			}
			double halvings = all - log2Left(remaining, likely, last, tile, temperatures);
			if (halvings >= MIN_HALVINGS && halvings / ticks > bestRate)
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

	/** The Wilderness above ground, where all its hot/cold spots are: the same box as Shortest Path's. */
	private static final int WILDERNESS_WEST = 2944;
	private static final int WILDERNESS_SOUTH = 3525;
	private static final int WILDERNESS_SIZE = 448;

	/** Whether the tile is in the Wilderness (above ground). */
	public static boolean inWilderness(WorldPoint tile)
	{
		return tile.getX() >= WILDERNESS_WEST && tile.getX() < WILDERNESS_WEST + WILDERNESS_SIZE
			&& tile.getY() >= WILDERNESS_SOUTH && tile.getY() < WILDERNESS_SOUTH + WILDERNESS_SIZE;
	}

	/** Whether every one of the spots is in the Wilderness: only then is going there worth it. */
	public static boolean allInWilderness(Collection<HotColdLocation> spots)
	{
		return spots.stream().allMatch(spot -> inWilderness(spot.getWorldPoint()));
	}

	/** The spots outside the Wilderness, or all of them when every one is in it. */
	public static List<HotColdLocation> outsideWildernessFirst(Collection<HotColdLocation> spots)
	{
		boolean wildernessOk = allInWilderness(spots);
		return spots.stream().filter(spot -> wildernessOk || !inWilderness(spot.getWorldPoint())).collect(Collectors.toList());
	}

	/**
	 * The remaining spots whose centre fits every reading so far, or all of them when none does. RuneLite's solver also
	 * keeps a spot when only the edge of its dig area fits a reading (the spots' centres may be a little off); counting
	 * such a spot like the others made the plan feel on and on, waiting for a reading that told it apart.
	 */
	static Collection<HotColdLocation> likely(Collection<HotColdLocation> remaining, List<Reading> readings,
		Set<HotColdTemperature> temperatures)
	{
		List<HotColdLocation> likely = remaining.stream()
			.filter(spot -> readings.stream().allMatch(reading ->
				temperatureAt(temperatures, reading.at.distanceTo2D(spot.getWorldPoint())) == reading.temperature))
			.collect(Collectors.toList());
		return likely.isEmpty() ? remaining : likely;
	}

	/** The spots a reading at this tile is expected to leave, as a power of 2, each likely spot being the answer as often. */
	private static double log2Left(Collection<HotColdLocation> remaining, Collection<HotColdLocation> likely,
		@Nullable WorldPoint last, WorldPoint at, Set<HotColdTemperature> temperatures)
	{
		Map<List<Object>, Double> left = new HashMap<>();
		double total = 0;
		for (HotColdLocation answer : likely)
		{
			HotColdTemperature temperature = temperatureAt(temperatures, at.distanceTo2D(answer.getWorldPoint()));
			HotColdTemperatureChange change = change(answer.getWorldPoint(), at, last);
			total += left.computeIfAbsent(Arrays.asList(temperature, change),
				reading -> log2(keep(remaining, at, last, temperature, change).size()));
		}
		return total / likely.size();
	}

	/** The temperature the device reads this many tiles from the spot, or null when out of every range. */
	@Nullable
	public static HotColdTemperature temperatureAt(Set<HotColdTemperature> temperatures, int distance)
	{
		for (HotColdTemperature temperature : temperatures)
		{
			if (distance >= temperature.getMinDistance() && distance <= temperature.getMaxDistance())
			{
				return temperature;
			}
		}
		return null;
	}

	/** Warmer, colder or the same, for a spot here, felt at a tile after the last one; null for the first reading. */
	@Nullable
	public static HotColdTemperatureChange change(WorldPoint spot, WorldPoint at, @Nullable WorldPoint last)
	{
		if (last == null)
		{
			return null;
		}
		int now = spot.distanceTo2D(at);
		int before = spot.distanceTo2D(last);
		return now < before ? HotColdTemperatureChange.WARMER
			: now > before ? HotColdTemperatureChange.COLDER : HotColdTemperatureChange.SAME;
	}

	/**
	 * The spots RuneLite's solver keeps after this reading at this tile, the last reading having been at last.
	 */
	public static List<HotColdLocation> keep(Collection<HotColdLocation> spots, WorldPoint at, @Nullable WorldPoint last,
		@Nullable HotColdTemperature temperature, @Nullable HotColdTemperatureChange change)
	{
		List<HotColdLocation> kept = new ArrayList<>();
		if (temperature == null)
		{
			return kept;
		}
		Rectangle max = square(at, temperature.getMaxDistance());
		Rectangle min = square(at, temperature.getMinDistance());
		for (HotColdLocation spot : spots)
		{
			Rectangle rect = spot.getRect();
			if (min.contains(rect) || !max.intersects(rect))
			{
				continue;
			}
			if (last != null && change != null)
			{
				int now = spot.getWorldPoint().distanceTo2D(at);
				int before = spot.getWorldPoint().distanceTo2D(last);
				if (change == HotColdTemperatureChange.COLDER ? now <= before
					: change == HotColdTemperatureChange.WARMER ? now >= before : now != before)
				{
					continue;
				}
			}
			kept.add(spot);
		}
		return kept;
	}

	private static Rectangle square(WorldPoint centre, int radius)
	{
		return new Rectangle(centre.getX() - radius, centre.getY() - radius, 2 * radius + 1, 2 * radius + 1);
	}
}
