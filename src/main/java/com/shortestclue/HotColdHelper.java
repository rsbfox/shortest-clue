package com.shortestclue;

import com.google.common.collect.Sets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.HotColdClue;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdArea;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdSolver;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperature;

/**
 * Hot/cold clues: where to feel the strange device next ({@link HotColdPlanner}). After each reading it asks Shortest
 * Path, without showing anything, for the route to each area's remaining spots, or to each spot once few are left: the
 * tiles along those routes, after its teleports too, are the places tried for the next reading.
 */
@Singleton
class HotColdHelper
{
	private static final String QUERY_PREFIX = "shortestclue-hotcold-";
	/** A transport moving the player at least this far counts as a teleport. */
	private static final int TELEPORT_DISTANCE = 30;
	/** Queries with no answer by then (no Shortest Path, say) are given up, so the path isn't held up. */
	private static final int QUERY_TICKS = 20;
	/**
	 * With this many spots left or fewer, each gets a route of its own. Shortest Path works them out one at a time, and
	 * the 12 areas on the main map already take this many.
	 */
	static final int ROUTE_PER_SPOT = 12;
	/** Hot/cold spots are all on the main map, below this y; caves, houses and instances are above it. */
	private static final int MAIN_MAP_TOP = 4200;
	/** Landing this near a tile of the routes, the player is still on them. */
	private static final int ON_ROUTE_DISTANCE = 5;
	/** Running moves the player two tiles a tick. */
	private static final double TICKS_PER_TILE = 0.5;

	private final Client client;
	private final ShortestPathClient shortestPath;

	/** The solver of the clue all this is about; a new one (the clue read again) starts over. */
	private HotColdSolver solver;
	private Set<HotColdTemperature> temperatures;
	/**
	 * The spots whose centre didn't fit a reading. RuneLite's solver keeps those with only the edge of their dig area in
	 * its range (the centres may be a little off); counting them like the others made the plan feel on and on, waiting
	 * for a reading that told them apart.
	 */
	private final Set<HotColdLocation> unlikely = EnumSet.noneOf(HotColdLocation.class);
	/** What the routes were asked for: the number of spots left and the last reading's tile. Null to ask again. */
	private List<Object> askedFor;
	/** The tiles along the routes, with the ticks to get to each. */
	private final Map<WorldPoint, Double> places = new HashMap<>();
	/** Queries waiting for an answer, by id: their targets. */
	private final Map<String, Set<WorldPoint>> pending = new HashMap<>();
	private int queryCount;
	private int askedTick;

	/** Where to feel the device next; null when nowhere (yet). */
	private WorldPoint feelTile;
	/** Where the player was a tick ago. */
	private WorldPoint playerBefore;

	@Inject
	HotColdHelper(Client client, ShortestPathClient shortestPath)
	{
		this.client = client;
		this.shortestPath = shortestPath;
	}

	/** Works out where to feel the device next for this clue, once a tick on the client thread. Null clears it. */
	void update(@Nullable ClueScroll clue, Set<Integer> carried)
	{
		HotColdSolver current = clue instanceof HotColdClue ? ((HotColdClue) clue).getHotColdSolver() : null;
		if (current != this.solver)
		{
			this.solver = current;
			this.unlikely.clear();
			this.askedFor = null;
			this.places.clear();
			this.pending.clear();
			this.feelTile = null;
			this.playerBefore = null;
		}
		if (current == null)
		{
			return;
		}
		this.temperatures = ((HotColdClue) clue).isBeginner() ? HotColdTemperature.BEGINNER_HOT_COLD_TEMPERATURES
			: HotColdTemperature.MASTER_HOT_COLD_TEMPERATURES;
		WorldPoint last = current.getLastWorldPoint();
		if (last == null && !carried.containsAll(device((HotColdClue) clue)))
		{
			// The device comes first, from Reldo or Jorral
			this.feelTile = null;
			this.askedFor = null;
			return;
		}

		WorldPoint player = client.getLocalPlayer().getWorldLocation();
		boolean teleported = this.playerBefore != null && this.playerBefore.distanceTo2D(player) >= TELEPORT_DISTANCE;
		this.playerBefore = player;
		List<Object> asking = Arrays.asList(current.getPossibleLocations().size(), last);
		boolean newReading = !asking.equals(this.askedFor);
		if (teleported && !newReading && this.feelTile != null && canFeelAt(player) && !player.equals(this.feelTile))
		{
			// Teleports land a few tiles off: feel there unless the tile is better by more than a step's worth
			this.feelTile = feelAt(Map.of(player, 0.0, this.feelTile, TICKS_PER_TILE));
		}
		if (newReading || teleported && !player.equals(this.feelTile) && offRoutes(player))
		{
			this.askedFor = asking;
			this.askedTick = client.getTickCount();
			this.feelTile = null;
			this.places.clear();
			this.pending.clear();
			if (current.getPossibleLocations().size() > 1)
			{
				routeTargets(current.getPossibleLocations()).forEach(this::ask);
			}
		}
		if (client.getTickCount() - this.askedTick > QUERY_TICKS)
		{
			this.pending.clear();
		}
		if (this.feelTile == null && this.pending.isEmpty())
		{
			// It stays while the player goes there: from each tile on the way another would score a little better
			Map<WorldPoint, Double> tiles = new HashMap<>(this.places);
			stepTiles(player).forEach(tile -> tiles.put(tile, tile.equals(player) ? 0.0 : 1.0));
			this.feelTile = feelAt(tiles);
		}
	}

	private WorldPoint feelAt(Map<WorldPoint, Double> tiles)
	{
		Set<HotColdLocation> remaining = this.solver.getPossibleLocations();
		Set<HotColdLocation> likely = Sets.difference(remaining, this.unlikely).immutableCopy();
		return HotColdPlanner.feelAt(remaining, likely.isEmpty() ? remaining : likely, this.solver.getLastWorldPoint(), tiles,
			this.temperatures);
	}

	/** Whether the routes don't go where the player landed: they start from the wrong place now. */
	private boolean offRoutes(WorldPoint now)
	{
		return !this.places.isEmpty() && onMainMap(now)
			&& this.places.keySet().stream().noneMatch(tile -> tile.distanceTo2D(now) <= ON_ROUTE_DISTANCE);
	}

	/** Whether the tile is on the main map, where the hot/cold spots are; not in a cave, a house or an instance. */
	private static boolean onMainMap(WorldPoint tile)
	{
		return tile.getY() < MAIN_MAP_TOP;
	}

	/** Where to feel the device next, for the path and the overlay; null when nowhere. */
	@Nullable
	WorldPoint feelTile()
	{
		return this.feelTile;
	}

	/** Whether Shortest Path's answers are awaited: a new path now would cancel them. */
	boolean waiting()
	{
		return !this.pending.isEmpty();
	}

	/** Notes what the device says, the way RuneLite's clue plugin reads it. */
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (this.solver == null || event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
		{
			return;
		}
		HotColdTemperature temperature = HotColdTemperature.getFromTemperatureSet(this.temperatures, event.getMessage());
		if (temperature != null)
		{
			WorldPoint at = WorldPoint.getMirrorPoint(client.getLocalPlayer().getWorldLocation(), true);
			Arrays.stream(HotColdLocation.values())
				.filter(spot -> HotColdPlanner.temperatureAt(this.temperatures, spot, at) != temperature)
				.forEach(this.unlikely::add);
		}
	}

	/** Shortest Path's answer to one of the route queries. */
	@Subscribe
	@SuppressWarnings("unchecked")
	public void onPluginMessage(PluginMessage event)
	{
		Map<String, Object> data = event.getData();
		Set<WorldPoint> targets = ShortestPathClient.isQueryResult(event) ? this.pending.remove(data.get("id")) : null;
		if (targets == null)
		{
			// Not ours, or for spots since narrowed down
			return;
		}
		if ("CANCELLED".equals(data.get("reason")))
		{
			// By a new path; QUERY_TICKS ends the asking
			ask(targets);
			return;
		}
		addRoute((List<WorldPoint>) data.get("path"), (Integer) data.get("cost"));
	}

	/**
	 * The tiles along this route on the main map, with the ticks to run to each. The route's cost counts a tick per tile
	 * and each teleport's time (a minigame teleport's 24 ticks, say) but not which teleport took how long, so all that
	 * time is counted from the first one on.
	 */
	void addRoute(List<WorldPoint> path, @Nullable Integer cost)
	{
		int teleportTicks = 0;
		for (int i = 0; i < path.size(); i++)
		{
			if (i > 0 && path.get(i).distanceTo2D(path.get(i - 1)) >= TELEPORT_DISTANCE)
			{
				teleportTicks = Math.max(0, cost - (path.size() - 1));
			}
			if (onMainMap(path.get(i)))
			{
				this.places.merge(path.get(i), i * TICKS_PER_TILE + teleportTicks, Math::min);
			}
		}
	}

	/**
	 * The targets of each route to ask for: a single spot when few are left, else an area's spots, for the route to the
	 * nearest of them.
	 */
	static Collection<Set<WorldPoint>> routeTargets(Collection<HotColdLocation> remaining)
	{
		// Not worth a route into the Wilderness while spots elsewhere are left
		Collection<HotColdLocation> spots = HotColdPlanner.outsideWildernessFirst(remaining);
		if (spots.size() <= ROUTE_PER_SPOT)
		{
			return spots.stream().map(spot -> Set.of(spot.getWorldPoint())).collect(Collectors.toList());
		}
		Map<HotColdArea, Set<WorldPoint>> byArea = new EnumMap<>(HotColdArea.class);
		for (HotColdLocation spot : spots)
		{
			byArea.computeIfAbsent(spot.getHotColdArea(), area -> new HashSet<>()).add(spot.getWorldPoint());
		}
		return byArea.values();
	}

	private void ask(Set<WorldPoint> targets)
	{
		String id = QUERY_PREFIX + (++this.queryCount);
		this.pending.put(id, targets);
		shortestPath.query(id, client.getLocalPlayer().getWorldLocation(), targets, List.of());
	}

	/** Whether a reading here tells anything about the spots, which are on the main map. */
	private boolean canFeelAt(WorldPoint player)
	{
		WorldView view = client.getTopLevelWorldView();
		return onMainMap(player) && view != null && !view.isInstance();
	}

	/** The player's tile and the tiles around it that are one step away, with no wall or fence between. */
	private List<WorldPoint> stepTiles(WorldPoint player)
	{
		List<WorldPoint> tiles = new ArrayList<>();
		WorldView view = client.getTopLevelWorldView();
		if (!canFeelAt(player))
		{
			return tiles;
		}
		tiles.add(player);
		if (LocalPoint.fromWorld(view, player) == null)
		{
			return tiles;
		}
		WorldArea area = player.toWorldArea();
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				if ((dx != 0 || dy != 0) && area.canTravelInDirection(view, dx, dy))
				{
					tiles.add(player.dx(dx).dy(dy));
				}
			}
		}
		return tiles;
	}

	/** The strange device for this clue: beginner and master clues each have their own. */
	static Set<Integer> device(HotColdClue clue)
	{
		return Set.of(clue.isBeginner() ? ItemID.BEGINNER_DEVICE : ItemID.MASTER_DEVICE);
	}
}
