package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdArea;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdSolver;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperature;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperatureChange;
import org.junit.Test;

/**
 * Plays every master and every beginner hot/cold clue to the end, once with each spot as the answer, the way the
 * planner says: feel at a tile on the way to the spots left, on foot or by teleport, or go to the nearest one. The
 * readings come from the answer's distance, and RuneLite's own solver narrows the spots alongside the planner's copy of
 * its rules. Every walk is a straight line.
 */
public class HotColdSimulationTest
{
	private static final WorldPoint JORRAL = new WorldPoint(2436, 3347, 0);
	private static final WorldPoint RELDO = new WorldPoint(3211, 3494, 0);

	/** Teleport landings a well-equipped player might have (roughly where they land). */
	static final Map<WorldPoint, Integer> LANDINGS = landings(
		"Varrock Teleport", 3213, 3424, "Lumbridge Teleport", 3222, 3218, "Falador Teleport", 2965, 3378,
		"Camelot Teleport", 2757, 3477, "Ardougne Teleport", 2662, 3305, "Watchtower Teleport", 2584, 3097,
		"Trollheim Teleport", 2890, 3676, "Kourend Castle Teleport", 1643, 3673, "Amulet of glory: Draynor", 3105, 3251,
		"Amulet of glory: Al Kharid", 3293, 3163, "Amulet of glory: Edgeville", 3087, 3496,
		"Amulet of glory: Karamja", 2918, 3176, "Kharyrll Teleport", 3493, 3472, "Teleport crystal: Lletya", 2330, 3172,
		"Enchanted lyre: Rellekka", 2643, 3676, "Games necklace: Burthorpe", 2898, 3553,
		"Ring of dueling: Castle Wars", 2440, 3090, "Feldip hills: Gu'Tanoth", 2513, 3046,
		"Desert amulet: Nardah", 3423, 2917, "Pollnivneach Teleport", 3359, 2972, "Ectophial", 3659, 3517,
		"Skills necklace: Fishing Guild", 2611, 3392, "Games necklace: Barbarian Outpost", 2519, 3571,
		"Xeric's talisman: Hosidius", 1744, 3517, "Skills necklace: Farming Guild", 1249, 3718,
		"Mount Karuulm Teleport", 1311, 3796, "Fairy ring: Mos Le'Harmless", 3684, 2970,
		"Fairy ring: Wilderness", 3129, 3496, "Burning amulet: Chaos Temple", 3236, 3638, "Fairy ring: Ape Atoll", 2740, 2738,
		"Tithe Farm Minigame Teleport", 1792, 3501, "Castle Wars Minigame Teleport", 2442, 3093);

	static final class Result
	{
		int readings;
		int digs;
		boolean solved;
		int left;
		/** Roughly how long the clue took: teleports and walks, and each reading. */
		int ticks;
	}

	@Test
	public void everyMasterSpotIsFoundAndNeverRuledOut()
	{
		report("Master", play(false, JORRAL, LANDINGS));
	}

	@Test
	public void everyBeginnerSpotIsFoundAndNeverRuledOut()
	{
		report("Beginner", play(true, RELDO, LANDINGS));
	}

	@Test
	public void withNoTeleportsEverySpotIsStillFound()
	{
		report("Master, no teleports", play(false, JORRAL, Map.of()));
	}

	@Test
	public void theDeviceMessagesReadBackAsTheSameReading()
	{
		for (HotColdTemperature temperature : HotColdTemperature.values())
		{
			Set<HotColdTemperature> set = EnumSet.copyOf(HotColdTemperature.MASTER_HOT_COLD_TEMPERATURES);
			if (!set.contains(temperature))
			{
				set = HotColdTemperature.BEGINNER_HOT_COLD_TEMPERATURES;
			}
			for (HotColdTemperatureChange change : new HotColdTemperatureChange[]{null, HotColdTemperatureChange.WARMER,
				HotColdTemperatureChange.COLDER, HotColdTemperatureChange.SAME})
			{
				String message = message(temperature, change);
				assertEquals(message, temperature, HotColdTemperature.getFromTemperatureSet(set, message));
				assertEquals(message, change, HotColdTemperatureChange.of(message));
			}
		}
	}

	@Test
	public void aTileThatTellsNothingIsNotSuggested()
	{
		// So far from both spots that a reading there is the same for either
		List<HotColdLocation> two = List.of(HotColdLocation.values()[0], HotColdLocation.values()[1]);
		assertNull(feelAt(two, null, Map.of(new WorldPoint(0, 0, 0), 0.0)));
	}

	@Test
	public void theLastTileIsNotFeltAgain()
	{
		List<HotColdLocation> master = master();
		assertEquals(JORRAL, feelAt(master, null, Map.of(JORRAL, 0.0)));
		assertNull(feelAt(master, JORRAL, Map.of(JORRAL, 0.0)));
	}

	@Test
	public void theTimeToGetThereCounts()
	{
		// Varrock tells the master spots apart much better than Aldarin: worth more ticks, but not any number
		WorldPoint aldarin = new WorldPoint(1390, 2930, 0);
		WorldPoint varrock = new WorldPoint(3213, 3424, 0);
		List<HotColdLocation> master = master();
		assertEquals(varrock, feelAt(master, null, Map.of(aldarin, 5.0, varrock, 5.0)));
		assertEquals(aldarin, feelAt(master, null, Map.of(aldarin, 5.0, varrock, 500.0)));
	}

	@Test
	public void theWildernessBoxHoldsExactlyTheWildernessSpots()
	{
		for (HotColdLocation spot : HotColdLocation.values())
		{
			assertEquals(spot.name(), spot.getHotColdArea() == HotColdArea.WILDERNESS,
				HotColdPlanner.inWilderness(spot.getWorldPoint()));
		}
	}

	@Test
	public void aWildernessTileOnlyWhenEverySpotLeftIsThere()
	{
		Map<WorldPoint, Double> wildOnly = Map.of(new WorldPoint(3227, 3667, 0), 5.0);
		HotColdLocation outside = master().stream()
			.filter(l -> l.getHotColdArea() != HotColdArea.WILDERNESS).findFirst().orElseThrow();
		List<HotColdLocation> mixed = List.of(HotColdLocation.WILDERNESS_20, HotColdLocation.WILDERNESS_27, outside);
		assertNull("spots outside are left: not into the Wilderness", feelAt(mixed, null, wildOnly));
		assertEquals(List.of(outside), List.copyOf(HotColdPlanner.outsideWildernessFirst(mixed)));

		List<HotColdLocation> wild = List.of(HotColdLocation.WILDERNESS_20, HotColdLocation.WILDERNESS_27);
		assertNotNull("every spot left is in the Wilderness", feelAt(wild, null, wildOnly));
		assertEquals(wild, List.copyOf(HotColdPlanner.outsideWildernessFirst(wild)));
	}

	@Test
	public void oneSpotLeftIsDug()
	{
		assertNull(feelAt(List.of(HotColdLocation.values()[0]), null, Map.of(JORRAL, 0.0)));
	}

	private static WorldPoint feelAt(List<HotColdLocation> remaining, WorldPoint last, Map<WorldPoint, Double> places)
	{
		return HotColdPlanner.feelAt(remaining, remaining, last, places, HotColdTemperature.MASTER_HOT_COLD_TEMPERATURES);
	}

	private static boolean allInWilderness(List<HotColdLocation> spots)
	{
		return spots.stream().allMatch(spot -> HotColdPlanner.inWilderness(spot.getWorldPoint()));
	}

	private static List<HotColdLocation> master()
	{
		return Arrays.stream(HotColdLocation.values()).filter(l -> !l.isBeginnerClue()).collect(Collectors.toList());
	}

	private static List<Result> play(boolean beginner, WorldPoint start, Map<WorldPoint, Integer> landings)
	{
		Set<HotColdTemperature> temperatures = beginner ? HotColdTemperature.BEGINNER_HOT_COLD_TEMPERATURES
			: HotColdTemperature.MASTER_HOT_COLD_TEMPERATURES;
		List<HotColdLocation> all = Arrays.stream(HotColdLocation.values())
			.filter(l -> l.isBeginnerClue() == beginner).collect(Collectors.toList());
		List<Result> results = new ArrayList<>();
		for (HotColdLocation answer : all)
		{
			results.add(playOne(answer, all, start, landings, temperatures));
		}
		return results;
	}

	static Result playOne(HotColdLocation answer, List<HotColdLocation> all, WorldPoint start,
		Map<WorldPoint, Integer> landings, Set<HotColdTemperature> temperatures)
	{
		HotColdSolver solver = new HotColdSolver(new HashSet<>(all));
		List<HotColdLocation> remaining = new ArrayList<>(all);
		WorldPoint player = start;
		WorldPoint last = null;
		Set<WorldPoint> dugAt = new HashSet<>();
		List<HotColdLocation> likely = new ArrayList<>(all);
		Result result = new Result();
		while (result.readings < 60)
		{
			Map<WorldPoint, Double> places = places(player, remaining, landings);
			WorldPoint feelAt = HotColdPlanner.feelAt(remaining, likely.isEmpty() ? remaining : likely, last, places, temperatures);
			if (remaining.size() == 1)
			{
				result.solved = true;
				break;
			}
			if (feelAt != null)
			{
				assertTrue("into the Wilderness with spots elsewhere left",
					allInWilderness(remaining) || !HotColdPlanner.inWilderness(feelAt));
				result.ticks += places.get(feelAt) + HotColdPlanner.READING_TICKS;
				player = feelAt;
			}
			else
			{
				// Walk to the nearest spot left not yet tried and feel the device there, one in the Wilderness only
				// when every spot left is there
				WorldPoint from = player;
				List<WorldPoint> allowed = HotColdPlanner.outsideWildernessFirst(remaining).stream()
					.map(HotColdLocation::getWorldPoint).collect(Collectors.toList());
				HotColdLocation nearest = remaining.stream()
					.filter(l -> allowed.contains(l.getWorldPoint()) || dugAt.containsAll(allowed))
					.filter(l -> !dugAt.contains(l.getWorldPoint()))
					.min(Comparator.comparingInt(l -> l.getWorldPoint().distanceTo2D(from))).orElse(null);
				if (nearest == null)
				{
					break;
				}
				result.digs++;
				result.ticks += player.distanceTo2D(nearest.getWorldPoint()) / 2 + HotColdPlanner.READING_TICKS;
				player = nearest.getWorldPoint();
				dugAt.add(player);
				if (nearest == answer)
				{
					// Digging on the answer finds the casket
					result.solved = true;
					remaining.retainAll(List.of(answer));
					break;
				}
			}
			WorldPoint at = player;
			HotColdTemperature temperature = HotColdPlanner.temperatureAt(temperatures, answer, at);
			HotColdTemperatureChange change = HotColdPlanner.change(answer, at, last);
			result.readings++;
			remaining = HotColdPlanner.keep(remaining, at, last, temperature, change);
			likely.removeIf(spot -> HotColdPlanner.temperatureAt(temperatures, spot, at) != temperature);
			likely.retainAll(remaining);
			solver.signal(player, temperature, change);
			assertEquals("the planner keeps what RuneLite's solver keeps", new HashSet<>(solver.getPossibleLocations()),
				new HashSet<>(remaining));
			assertTrue(answer + " was ruled out", remaining.contains(answer));
			last = player;
		}
		result.left = remaining.size();
		return result;
	}

	/**
	 * The tiles on the way to the nearest spot left of each area, running straight there or from the teleport that gets
	 * there first, and the 8 around the player, with the ticks to each.
	 */
	private static Map<WorldPoint, Double> places(WorldPoint player, List<HotColdLocation> remaining,
		Map<WorldPoint, Integer> landings)
	{
		Map<WorldPoint, Double> places = new HashMap<>();
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				places.put(player.dx(dx).dy(dy), dx == 0 && dy == 0 ? 0.0 : 1.0);
			}
		}
		Map<WorldPoint, Integer> starts = new HashMap<>(landings);
		starts.put(player, 0);
		boolean wildernessOk = allInWilderness(remaining);
		remaining.stream().map(HotColdLocation::getHotColdArea).distinct().forEach(area ->
		{
			double soonest = Double.MAX_VALUE;
			WorldPoint from = null;
			WorldPoint to = null;
			for (HotColdLocation spot : remaining)
			{
				if (spot.getHotColdArea() != area || (area == HotColdArea.WILDERNESS && !wildernessOk))
				{
					continue;
				}
				for (Map.Entry<WorldPoint, Integer> start : starts.entrySet())
				{
					double ticks = start.getValue() + start.getKey().distanceTo2D(spot.getWorldPoint()) / 2.0;
					if (ticks < soonest)
					{
						soonest = ticks;
						from = start.getKey();
						to = spot.getWorldPoint();
					}
				}
			}
			if (from != null)
			{
				int tiles = from.distanceTo2D(to);
				for (int i = 0; i <= tiles; i++)
				{
					WorldPoint tile = new WorldPoint(from.getX() + (to.getX() - from.getX()) * i / Math.max(1, tiles),
						from.getY() + (to.getY() - from.getY()) * i / Math.max(1, tiles), 0);
					places.merge(tile, starts.get(from) + i / 2.0, Math::min);
				}
			}
		});
		return places;
	}

	private static void report(String name, List<Result> results)
	{
		int unsolved = 0;
		int maxReadings = 0;
		double readings = 0;
		double digs = 0;
		double ticks = 0;
		for (Result r : results)
		{
			ticks += r.ticks;
			unsolved += r.solved ? 0 : 1;
			maxReadings = Math.max(maxReadings, r.readings);
			readings += r.readings;
			digs += r.digs;
		}
		int n = results.size();
		System.out.printf("HOTCOLD %s: %d spots, unsolved %d, readings avg %.1f max %d, per clue: spots walked"
			+ " to %.1f, ticks %.0f%n", name, n, unsolved, readings / n, maxReadings, digs / n, ticks / n);
		assertEquals(name + ": every clue solved", 0, unsolved);
	}

	private static Map<WorldPoint, Integer> landings(Object... values)
	{
		Map<WorldPoint, Integer> landings = new LinkedHashMap<>();
		for (int i = 0; i < values.length; i += 3)
		{
			// Spells and jewellery about 5 ticks; fairy rings a walk to one first; minigame teleports their 24 ticks
			String name = (String) values[i];
			int ticks = name.contains("Minigame") ? 24 : name.startsWith("Fairy ring") ? 40 : 5;
			landings.put(new WorldPoint((int) values[i + 1], (int) values[i + 2], 0), ticks);
		}
		return landings;
	}

	/** The message the device gives for this reading, as RuneLite's clue plugin reads it. */
	private static String message(HotColdTemperature temperature, HotColdTemperatureChange change)
	{
		String start = "The device is " + temperature.getText();
		if (change == null)
		{
			return start + ".";
		}
		// The words HotColdTemperatureChange.of looks for
		String words = change == HotColdTemperatureChange.WARMER ? "and warmer than"
			: change == HotColdTemperatureChange.COLDER ? "but colder than" : "and the same temperature as";
		return start + ", " + words + " last time.";
	}
}
