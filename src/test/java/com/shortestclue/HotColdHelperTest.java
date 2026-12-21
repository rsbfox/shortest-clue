package com.shortestclue;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.cluescrolls.clues.HotColdClue;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdSolver;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperature;
import org.junit.Before;
import org.junit.Test;

public class HotColdHelperTest
{
	private static final String BEGINNER_TEXT = "Buried beneath the ground, who knows where it's found. Lucky for you,"
		+ " A man called Reldo may have a clue.";

	private static final WorldPoint RELDO = new WorldPoint(3211, 3494, 0);
	private static final Set<Integer> DEVICE = Set.of(ItemID.BEGINNER_DEVICE);

	private final Client client = mock(Client.class);
	private final Player player = mock(Player.class);
	private final ShortestPathClient shortestPath = mock(ShortestPathClient.class);
	private final HotColdHelper helper = new HotColdHelper(client, shortestPath);
	private final List<String> asked = new ArrayList<>();

	@Before
	public void setUp()
	{
		when(client.getLocalPlayer()).thenReturn(player);
		when(player.getWorldLocation()).thenReturn(RELDO);
		doAnswer(call -> asked.add(call.getArgument(0))).when(shortestPath).query(any(), any(), any(), any());
	}

	@Test
	public void everyTileOfARouteIsAPlaceToFeelWithTheTicksToRunThere() throws Exception
	{
		WorldPoint start = new WorldPoint(3200, 3200, 0);
		WorldPoint step = new WorldPoint(3201, 3201, 0);
		WorldPoint camelot = new WorldPoint(2757, 3477, 0);
		WorldPoint door = new WorldPoint(2758, 3478, 0);
		// Three moves, and 4 ticks more for the teleport
		helper.addRoute(List.of(start, step, camelot, door), 7);
		assertEquals(Map.of(start, 0.0, step, 0.5, camelot, 5.0, door, 5.5), field(helper, "places"));

		// Another route gets to the door sooner
		helper.addRoute(List.of(start, door), 1);
		assertEquals(0.5, ((Map<?, ?>) field(helper, "places")).get(door));
	}

	@Test
	public void aHouseOrCaveOnTheWayIsNoPlaceToFeel() throws Exception
	{
		WorldPoint start = new WorldPoint(3200, 3200, 0);
		WorldPoint house = new WorldPoint(1858, 7051, 0);
		helper.addRoute(List.of(start, house), 5);
		assertEquals(Set.of(start), ((Map<?, ?>) field(helper, "places")).keySet());
	}

	@Test
	public void theTileIsChosenOnceTheRoutesAreInAndStaysUntilTheReading()
	{
		HotColdClue clue = HotColdClue.forText(BEGINNER_TEXT, -1);
		helper.update(clue, DEVICE);
		assertTrue(helper.waiting());
		assertNull(helper.feelTile());

		answerAll();
		helper.update(clue, DEVICE);
		WorldPoint tile = helper.feelTile();
		assertNotNull(tile);

		int before = asked.size();
		when(player.getWorldLocation()).thenReturn(RELDO.dx(20));
		helper.update(clue, DEVICE);
		assertEquals("the same tile while going there", tile, helper.feelTile());
		assertEquals(before, asked.size());
	}

	@Test
	public void teleportingOffTheRoutesAsksForNewOnes()
	{
		HotColdClue clue = HotColdClue.forText(BEGINNER_TEXT, -1);
		helper.update(clue, DEVICE);
		answerAll();
		helper.update(clue, DEVICE);
		int before = asked.size();

		// Landing on a route is part of the way there
		when(player.getWorldLocation()).thenReturn(new WorldPoint(3000, 3400, 0));
		helper.update(clue, DEVICE);
		assertEquals(before, asked.size());

		when(player.getWorldLocation()).thenReturn(new WorldPoint(2440, 3090, 0));
		helper.update(clue, DEVICE);
		assertTrue(asked.size() > before);
		assertTrue(helper.waiting());
	}

	@Test
	public void landingWhereAReadingTellsAsMuchMovesTheTileThere()
	{
		when(client.getTopLevelWorldView()).thenReturn(mock(WorldView.class));
		HotColdClue clue = HotColdClue.forText(BEGINNER_TEXT, -1);
		helper.update(clue, DEVICE);
		answerAll();
		helper.update(clue, DEVICE);
		WorldPoint tile = helper.feelTile();
		int before = asked.size();
		when(player.getWorldLocation()).thenReturn(new WorldPoint(1200, 3900, 0));
		helper.update(clue, DEVICE);
		assertNull("too far from every spot to tell them apart, so new routes first", helper.feelTile());
		assertTrue(asked.size() > before);

		answerAll();
		when(player.getWorldLocation()).thenReturn(new WorldPoint(1201, 3900, 0));
		helper.update(clue, DEVICE);
		assertEquals(tile, helper.feelTile());
		WorldPoint landing = tile.dx(1);
		when(player.getWorldLocation()).thenReturn(landing);
		helper.update(clue, DEVICE);
		assertEquals(landing, helper.feelTile());

		// Running on doesn't take the tile along
		when(player.getWorldLocation()).thenReturn(landing.dx(1));
		helper.update(clue, DEVICE);
		assertEquals(landing, helper.feelTile());
	}

	@Test
	public void aTripElsewhereFirstStartsOverWithNewRoutes()
	{
		HotColdClue clue = HotColdClue.forText(BEGINNER_TEXT, -1);
		helper.update(clue, DEVICE);
		helper.update(null, DEVICE);
		assertFalse("the trip's path isn't held up", helper.waiting());
		assertNull(helper.feelTile());

		int before = asked.size();
		helper.update(clue, DEVICE);
		assertTrue(asked.size() > before);
		assertTrue(helper.waiting());
	}

	/** Shortest Path's answer to each query: a route starting at Reldo, with a teleport to near Falador. */
	private void answerAll()
	{
		WorldPoint falador = new WorldPoint(3000, 3400, 0);
		for (String id : List.copyOf(asked))
		{
			answer(Map.of("id", id, "path", List.of(RELDO, falador, falador.dx(1)), "cost", 6));
		}
	}

	private void answer(Map<String, Object> data)
	{
		helper.onPluginMessage(new PluginMessage("shortestpath", "result", data));
	}

	@Test
	public void eachSpotGetsItsOwnRouteOnceFewAreLeft()
	{
		List<HotColdLocation> spots = Arrays.stream(HotColdLocation.values())
			.filter(spot -> !spot.isBeginnerClue() && !HotColdPlanner.inWilderness(spot.getWorldPoint()))
			.collect(Collectors.toList());
		List<HotColdLocation> few = spots.subList(0, HotColdHelper.ROUTE_PER_SPOT);
		assertTrue("some share an area",
			few.stream().map(HotColdLocation::getHotColdArea).distinct().count() < few.size());
		assertEquals(few.stream().map(spot -> Set.of(spot.getWorldPoint())).collect(Collectors.toSet()),
			new HashSet<>(HotColdHelper.routeTargets(few)));

		// One more spot, and it's a route for each area again
		List<HotColdLocation> more = spots.subList(0, HotColdHelper.ROUTE_PER_SPOT + 1);
		assertEquals(more.stream().map(HotColdLocation::getHotColdArea).distinct().count(),
			HotColdHelper.routeTargets(more).size());
		assertTrue("never more routes than that at once",
			HotColdHelper.routeTargets(spots).size() <= HotColdHelper.ROUTE_PER_SPOT);
	}

	@Test
	public void theWildernessGetsNoRouteWhileSpotsElsewhereAreLeft()
	{
		HotColdLocation wild = Arrays.stream(HotColdLocation.values())
			.filter(spot -> HotColdPlanner.inWilderness(spot.getWorldPoint())).findFirst().orElseThrow();
		HotColdLocation outside = HotColdLocation.ICE_MOUNTAIN;
		assertEquals(List.of(Set.of(outside.getWorldPoint())),
			List.copyOf(HotColdHelper.routeTargets(List.of(wild, outside))));
		assertEquals(List.of(Set.of(wild.getWorldPoint())), List.copyOf(HotColdHelper.routeTargets(List.of(wild))));
	}

	@Test
	public void aCancelledQueryIsAskedAgain()
	{
		helper.update(HotColdClue.forText(BEGINNER_TEXT, -1), DEVICE);
		int before = asked.size();
		answer(Map.of("id", "shortestclue-hotcold-0", "reason", "CANCELLED"));
		assertEquals("not a query of ours", before, asked.size());
		answer(Map.of("id", asked.get(0), "reason", "CANCELLED"));
		assertEquals(before + 1, asked.size());
		assertTrue(helper.waiting());
	}

	@Test
	public void withOneSpotLeftTheClueGivesThatSpotAsItsTarget()
	{
		HotColdClue clue = HotColdClue.forText(BEGINNER_TEXT, -1);
		HotColdSolver solver = clue.getHotColdSolver();
		HotColdLocation answer = HotColdLocation.ICE_MOUNTAIN;
		WorldPoint[] feel = {new WorldPoint(3211, 3494, 0), new WorldPoint(3007, 3490, 0)};
		for (WorldPoint at : feel)
		{
			solver.signal(at, HotColdPlanner.temperatureAt(HotColdTemperature.BEGINNER_HOT_COLD_TEMPERATURES, answer, at), null);
		}
		assertEquals(Set.of(answer), solver.getPossibleLocations());
		assertArrayEquals(new WorldPoint[]{answer.getWorldPoint()}, clue.getLocations(null));
	}

	private static Object field(Object target, String name) throws Exception
	{
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}
}
