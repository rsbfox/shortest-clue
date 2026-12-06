package com.shortestclue;

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Guice;
import java.util.List;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.npcoverlay.NpcOverlayService;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.cluescrolls.ClueScrollPlugin;
import net.runelite.client.plugins.cluescrolls.ClueScrollService;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CoordinateClue;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import org.junit.Before;
import org.junit.Test;

/**
 * Drives the plugin tick by tick with mocked RuneLite services and checks what it asks Shortest Path to do.
 */
public class PathLifecycleTest
{
	private static final WorldPoint PLAYER = new WorldPoint(3222, 3218, 0);
	private static final WorldPoint VARROCK = new WorldPoint(3212, 3428, 0);

	private final ClueScrollService clueService = mock(ClueScrollService.class);
	private final PluginManager pluginManager = mock(PluginManager.class);
	private final ShortestClueConfig config = mock(ShortestClueConfig.class);
	private final ShortestPathClient shortestPath = mock(ShortestPathClient.class);
	private final Client client = mock(Client.class);
	private ShortestCluePlugin plugin;

	@Before
	public void setUp()
	{
		Player player = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(player);
		when(player.getWorldLocation()).thenReturn(PLAYER);
		when(pluginManager.getPlugins()).thenReturn(List.of(mock(ClueScrollPlugin.class)));
		when(config.clearPathOnClueLost()).thenReturn(true);

		plugin = Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(client);
			binder.bind(ClientThread.class).toInstance(mock(ClientThread.class));
			binder.bind(PluginManager.class).toInstance(pluginManager);
			binder.bind(ClueScrollService.class).toInstance(clueService);
			binder.bind(ShortestClueConfig.class).toInstance(config);
			binder.bind(ShortestPathClient.class).toInstance(shortestPath);
			binder.bind(NpcOverlayService.class).toInstance(mock(NpcOverlayService.class));
		}).getInstance(ShortestCluePlugin.class);
	}

	private void tickWith(ClueScroll clue)
	{
		when(clueService.getClue()).thenReturn(clue);
		plugin.onGameTick(new GameTick());
	}

	private static ClueScroll clueAt(WorldPoint location)
	{
		return CrypticClue.builder().text("test clue").location(location).build();
	}

	private static ClueScroll clueWithoutLocation()
	{
		return CrypticClue.builder().text("test clue").build();
	}

	@Test
	public void pathsOnceForAClue()
	{
		tickWith(clueAt(VARROCK));
		tickWith(clueAt(VARROCK));
		verify(shortestPath, times(1)).requestPath(PLAYER, Set.of(VARROCK), List.of(), false);
	}

	@Test
	public void clueWithoutLocationClearsTheLastPath()
	{
		tickWith(clueAt(VARROCK));
		tickWith(clueWithoutLocation());
		verify(shortestPath).clearPath();
	}

	@Test
	public void clueThatFailsToResolveClearsTheLastPath()
	{
		tickWith(clueAt(VARROCK));
		// Without the Clue Scroll plugin, working out the destination throws
		when(pluginManager.getPlugins()).thenReturn(List.of());
		tickWith(clueAt(VARROCK));
		verify(shortestPath).clearPath();
	}

	@Test
	public void pathIsSentAgainAfterBeingCleared()
	{
		tickWith(clueAt(VARROCK));
		tickWith(clueWithoutLocation());
		tickWith(clueAt(VARROCK));
		verify(shortestPath, times(2)).requestPath(PLAYER, Set.of(VARROCK), List.of(), false);
	}

	@Test
	public void neverClearsAPathItDidNotSet()
	{
		tickWith(clueWithoutLocation());
		tickWith(null);
		when(pluginManager.getPlugins()).thenReturn(List.of());
		tickWith(clueAt(VARROCK));
		verify(shortestPath, never()).clearPath();
		verify(shortestPath, never()).requestPath(any(), any(), any(), anyBoolean());
	}

	@Test
	public void lostClueClearsOnlyWhenEnabled()
	{
		when(config.clearPathOnClueLost()).thenReturn(false);
		tickWith(clueAt(VARROCK));
		tickWith(null);
		verify(shortestPath, never()).clearPath();

		when(config.clearPathOnClueLost()).thenReturn(true);
		tickWith(null);
		verify(shortestPath).clearPath();
	}

	@Test
	public void spadeIsRequiredForDigCluesWhenEnabled()
	{
		ClueScroll dig = CoordinateClue.forLocation(new WorldPoint(2222, 3331, 0)); // a real elite coordinate clue
		assertTrue(dig.isRequiresSpade());
		// The tile we send, after any correction
		Set<WorldPoint> digSpot = ClueDestinations.forClue(dig, null);

		when(config.requireItems()).thenReturn(true);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, List.of(Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE)), false);
		reset(shortestPath);

		// Turning the setting off sends the path again without the spade
		when(config.requireItems()).thenReturn(false);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, List.of(), false);
	}

	@Test
	public void followingAdultDogReplacesTheSpade()
	{
		ClueScroll dig = CoordinateClue.forLocation(new WorldPoint(2222, 3331, 0));
		Set<WorldPoint> digSpot = ClueDestinations.forClue(dig, null);
		List<Set<Integer>> spade = List.of(Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE));
		when(config.requireItems()).thenReturn(true);

		follow(NpcID.CORGI_TAN);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, List.of(), false);
		reset(shortestPath);

		// Dismissing the dog asks for the spade again
		when(client.getFollower()).thenReturn(null);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, spade, false);
		reset(shortestPath);

		// A puppy can't dig
		follow(NpcID.CORGI_TAN_PUPPY);
		tickWith(dig);
		verify(shortestPath, never()).requestPath(any(), any(), any(), anyBoolean());
	}

	private void follow(int npcId)
	{
		NPC follower = mock(NPC.class);
		when(follower.getId()).thenReturn(npcId);
		when(client.getFollower()).thenReturn(follower);
	}
}
