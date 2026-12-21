package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.cluescrolls.ClueScrollPlugin;
import net.runelite.client.plugins.cluescrolls.ClueScrollService;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CoordinateClue;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.FaloTheBardClue;
import net.runelite.client.plugins.cluescrolls.clues.HotColdClue;
import net.runelite.client.plugins.cluescrolls.clues.SkillChallengeClue;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdLocation;
import net.runelite.client.plugins.cluescrolls.clues.hotcold.HotColdTemperature;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/**
 * Drives the plugin tick by tick with mocked RuneLite services and checks what it asks Shortest Path to do.
 */
public class PathLifecycleTest
{
	private static final String HOT_COLD = "Buried beneath the ground, who knows where it's found. Lucky for you,"
		+ " A man called Reldo may have a clue.";
	private static final WorldPoint PLAYER = new WorldPoint(3222, 3218, 0);
	private static final WorldPoint VARROCK = new WorldPoint(3212, 3428, 0);
	private static final Set<Integer> SPADE = Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE);
	private static final CrypticClue SPECTRES =
		CrypticClue.forText("You'll have to plug your nose if you use this source of herbs.");
	private static final KillSteps.KillStep SPECTRES_STEP = KillSteps.STEPS.get(SPECTRES.getText());

	private final Client client = mock(Client.class);
	private final ClueScrollService clueService = mock(ClueScrollService.class);
	private final PluginManager pluginManager = mock(PluginManager.class);
	private final ShortestClueConfig config = mock(ShortestClueConfig.class);
	private final ShortestPathClient shortestPath = mock(ShortestPathClient.class);
	private final KillOutlines killOutlines = mock(KillOutlines.class);
	private final StashOutline stashOutline = mock(StashOutline.class);
	private final StashReturn stashReturn = mock(StashReturn.class);
	private final StashUnits stashUnits = mock(StashUnits.class);
	private final WorldMapPointManager worldMap = mock(WorldMapPointManager.class);
	private HotColdHelper hotCold;
	private ShortestCluePlugin plugin;

	@Before
	public void setUp()
	{
		Player player = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(player);
		when(player.getWorldLocation()).thenReturn(PLAYER);
		when(pluginManager.getPlugins()).thenReturn(List.of(mock(ClueScrollPlugin.class)));
		when(config.clearPathOnClueLost()).thenReturn(true);

		Injector injector = Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(client);
			binder.bind(PluginManager.class).toInstance(pluginManager);
			binder.bind(ClueScrollService.class).toInstance(clueService);
			binder.bind(ShortestClueConfig.class).toInstance(config);
			binder.bind(ShortestPathClient.class).toInstance(shortestPath);
			binder.bind(KillOutlines.class).toInstance(killOutlines);
			binder.bind(ItemManager.class).toInstance(mock(ItemManager.class));
			binder.bind(WorldMapPointManager.class).toInstance(worldMap);
			binder.bind(ClientThread.class).toInstance(mock(ClientThread.class));
			binder.bind(ConfigManager.class).toInstance(mock(ConfigManager.class));
			binder.bind(EventBus.class).toInstance(mock(EventBus.class));
			binder.bind(OverlayManager.class).toInstance(mock(OverlayManager.class));
			binder.bind(StashOutline.class).toInstance(stashOutline);
			binder.bind(StashOverlay.class).toInstance(mock(StashOverlay.class));
			binder.bind(StashReturn.class).toInstance(stashReturn);
			binder.bind(StashUnits.class).toInstance(stashUnits);
		});
		plugin = injector.getInstance(ShortestCluePlugin.class);
		hotCold = injector.getInstance(HotColdHelper.class);
	}

	private void tickWith(ClueScroll clue)
	{
		when(clueService.getClue()).thenReturn(clue);
		plugin.onGameTick(new GameTick());
	}

	private void carry(int... itemIds)
	{
		ItemContainer inventory = mock(ItemContainer.class);
		when(inventory.getItems()).thenReturn(Arrays.stream(itemIds).mapToObj(id -> new Item(id, 1)).toArray(Item[]::new));
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inventory);
	}

	/** Shortest Path's answer to the last question about items, when these are the ones it finds. */
	@SuppressWarnings("unchecked")
	private void shortestPathFinds(Integer... itemIds)
	{
		ArgumentCaptor<List<Set<Integer>>> asked = ArgumentCaptor.forClass(List.class);
		verify(shortestPath, atLeastOnce()).query(eq("shortestclue-items"), any(), any(), asked.capture());
		List<List<Integer>> missing = asked.getValue().stream()
			.filter(group -> Collections.disjoint(group, List.of(itemIds))).map(List::copyOf).collect(Collectors.toList());
		answer("shortestclue-items", Map.of("reason", "TARGET_REACHED", "missingItems", missing));
	}

	/** Shortest Path's answer to one of the plugin's questions. */
	private void answer(String question, Map<String, Object> answer)
	{
		Map<String, Object> data = new HashMap<>(answer);
		data.put("id", question);
		plugin.onPluginMessage(new PluginMessage("shortestpath", "result", data));
	}

	/** RuneLite's emote clue for this unit. */
	@SuppressWarnings("unchecked")
	static EmoteClue emoteClue(STASHUnit unit)
	{
		try
		{
			Field clues = EmoteClue.class.getDeclaredField("CLUES");
			clues.setAccessible(true);
			return ((Collection<EmoteClue>) clues.get(null)).stream()
				.filter(clue -> clue.getStashUnit() == unit).findFirst().orElseThrow();
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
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
		verify(shortestPath, times(1)).requestPath(PLAYER, Set.of(VARROCK), List.of(), false, false);
	}

	@Test
	public void faloIsBroughtTheItemHeAsksFor()
	{
		ClueScroll grace = FaloTheBardClue.forText("A mark used to increase one's grace, found atop a seer's place.");
		Set<WorldPoint> falo = Set.of(ClueDestinations.FALO_THE_BARD_LOCATION);

		tickWith(grace);
		verify(shortestPath).requestPath(PLAYER, falo, List.of(), false, false);

		when(config.requireItems()).thenReturn(true);
		tickWith(grace);
		tickWith(grace);
		verify(shortestPath, times(1)).requestPath(PLAYER, falo, List.of(Set.of(ItemID.GRACE)), false, true);

		// Once it's carried, the path only goes to Falo
		carry(ItemID.GRACE);
		tickWith(grace);
		verify(shortestPath, times(2)).requestPath(PLAYER, falo, List.of(), false, false);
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
		verify(shortestPath, times(2)).requestPath(PLAYER, Set.of(VARROCK), List.of(), false, false);
	}

	@Test
	public void afterAClueIsGoneTheNextPathIsSentEvenToTheSamePlace()
	{
		when(config.clearPathOnClueLost()).thenReturn(false);
		tickWith(clueAt(VARROCK));
		tickWith(null);
		tickWith(clueAt(VARROCK));
		verify(shortestPath, times(2)).requestPath(PLAYER, Set.of(VARROCK), List.of(), false, false);
	}

	@Test
	public void neverClearsAPathItDidNotSet()
	{
		tickWith(clueWithoutLocation());
		tickWith(null);
		when(pluginManager.getPlugins()).thenReturn(List.of());
		tickWith(clueAt(VARROCK));
		verify(shortestPath, never()).clearPath();
		verify(shortestPath, never()).requestPath(any(), any(), any(), anyBoolean(), anyBoolean());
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
	public void theKeyIsMarkedWhereThePathGoes()
	{
		KeySteps.STEPS.forEach((step, key) ->
		{
			clearInvocations(shortestPath, worldMap);
			carry();
			tickWith(CrypticClue.forText(step));
			tickWith(CrypticClue.forText(step));
			InOrder pathThenQuery = inOrder(shortestPath);
			pathThenQuery.verify(shortestPath).requestPath(eq(PLAYER), eq(key.npcLocations), eq(List.of()), anyBoolean(), anyBoolean());
			WorldPoint spot = key.npcLocations.iterator().next();
			if (key.npcLocations.size() > 1)
			{
				pathThenQuery.verify(shortestPath).query("shortestclue-key", PLAYER, key.npcLocations, List.of());
				verify(worldMap, never()).add(any());
				answer("shortestclue-key", Map.of("reason", "CANCELLED"));
				verify(worldMap, never()).add(any());
				answer("shortestclue-key", Map.of("target", spot));
			}
			pathThenQuery.verifyNoMoreInteractions();
			ArgumentCaptor<WorldMapPoint> mark = ArgumentCaptor.forClass(WorldMapPoint.class);
			verify(worldMap).add(mark.capture());
			assertEquals(spot, mark.getValue().getWorldPoint());

			// Once the key is carried it's off the map, and an answer that comes late doesn't bring it back
			carry(key.keyItemId);
			tickWith(CrypticClue.forText(step));
			answer("shortestclue-key", Map.of("target", spot));
			verify(worldMap, times(1)).add(any());
		});
	}

	@Test
	public void spadeIsRequiredForDigCluesWhenEnabled()
	{
		ClueScroll dig = CoordinateClue.forLocation(new WorldPoint(2222, 3331, 0)); // a real elite coordinate clue
		assertTrue(dig.isRequiresSpade());
		// The tile we send, after any correction
		Set<WorldPoint> digSpot = ClueDestinations.forClue(dig, null);
		List<Set<Integer>> spade = List.of(Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE));

		when(config.requireItems()).thenReturn(true);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, spade, false, true);
		// With a spade the path ends near the spot as usual
		carry(ItemID.EASTER23_SPADE);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, spade, false, false);
		reset(shortestPath);

		// Turning the setting off sends the path again without the spade
		when(config.requireItems()).thenReturn(false);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, List.of(), false, false);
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
		verify(shortestPath).requestPath(PLAYER, digSpot, List.of(), false, false);
		reset(shortestPath);

		// Dismissing the dog asks for the spade again
		when(client.getFollower()).thenReturn(null);
		tickWith(dig);
		verify(shortestPath).requestPath(PLAYER, digSpot, spade, false, true);
		reset(shortestPath);

		// A puppy can't dig
		follow(NpcID.CORGI_TAN_PUPPY);
		tickWith(dig);
		verify(shortestPath, never()).requestPath(any(), any(), any(), anyBoolean(), anyBoolean());
	}

	private void follow(int npcId)
	{
		NPC follower = mock(NPC.class);
		when(follower.getId()).thenReturn(npcId);
		when(client.getFollower()).thenReturn(follower);
	}

	@Test
	public void aKillStepGoesToItsMonsterWithTheItemsNotCarried()
	{
		tickWith(SPECTRES);
		verify(killOutlines).show(SPECTRES_STEP.npcIds);
		verify(shortestPath).requestPath(PLAYER, SPECTRES_STEP.places, List.of(), false, false);

		when(config.requireItems()).thenReturn(true);
		tickWith(SPECTRES);
		verify(shortestPath).requestPath(PLAYER, SPECTRES_STEP.places, SPECTRES_STEP.items, false, true);

		carry(ItemID.SLAYER_NOSEPEG);
		tickWith(SPECTRES);
		verify(shortestPath, times(2)).requestPath(PLAYER, SPECTRES_STEP.places, List.of(), false, false);
	}

	@Test
	public void sherlocksKillChallengeGoesToTheMonsterThenBackToSherlock()
	{
		String text = "kill a fiyr shade inside mort'tons shade catacombs.";
		tickWith(SkillChallengeClue.forText(text, ""));
		verify(shortestPath).requestPath(PLAYER, KillSteps.STEPS.get(text).places, List.of(), false, false);

		// The game strikes the challenge through once it's completed
		tickWith(SkillChallengeClue.forText("", "<str>" + text + "</str>"));
		verify(shortestPath).requestPath(PLAYER, Set.of(ClueDestinations.SHERLOCK_LOCATION), List.of(), false, false);
	}

	@Test
	public void thePathBackToAStashUnitGoesWhenTheTripIsOver()
	{
		when(config.clearPathOnClueLost()).thenReturn(false);
		STASHUnit unit = STASHUnit.FINE_CLOTHES_ENTRANCE;
		EmoteClue putBack = emoteClue(unit);
		when(stashReturn.update(any(), any())).thenReturn(putBack);
		tickWith(null);
		verify(shortestPath).requestPath(PLAYER, Set.of(unit.getWorldPoints()), List.of(), false, true);

		when(stashReturn.update(any(), any())).thenReturn(null);
		tickWith(null);
		verify(shortestPath).clearPath();
	}

	@Test
	public void aFilledUnitIsVisitedFirstUnlessTheItemsAreCarried()
	{
		EmoteClue iffie = EmoteClue.forText("Cheer at Iffie Nitter. Equip a chef hat and a red cape.");
		Set<WorldPoint> unit = Set.of(iffie.getStashUnit().getWorldPoints());
		Set<WorldPoint> spot = ClueDestinations.forClue(iffie, null);
		when(config.requireItems()).thenReturn(true);
		when(stashUnits.isFilled(iffie.getStashUnit())).thenReturn(true);
		carry(ItemID.CHEFS_HAT);
		tickWith(iffie);
		verify(shortestPath).requestPath(PLAYER, unit, List.of(), false, true);

		carry(ItemID.CHEFS_HAT, ItemID.RED_CAPE);
		tickWith(iffie);
		verify(shortestPath).requestPath(PLAYER, spot, List.of(), false, false);

		// Not known to be filled: the items come from the bank
		when(stashUnits.isFilled(iffie.getStashUnit())).thenReturn(false);
		carry(ItemID.CHEFS_HAT);
		tickWith(iffie);
		verify(shortestPath).requestPath(PLAYER, spot,
			ClueItems.missing(ClueItems.sets(iffie), Set.of(ItemID.CHEFS_HAT), Set.of()), false, true);
	}

	@Test
	public void theEmoteSpotNextToAStashUnitIsShownOnceTheItemsAreOut()
	{
		EmoteClue lair = emoteClue(STASHUnit.KING_BLACK_DRAGONS_LAIR);
		Set<WorldPoint> spot = ClueDestinations.forClue(lair, null);
		tickWith(lair);
		verify(shortestPath).requestPath(PLAYER, spot, List.of(), true, false);

		tickWith(clueWithoutLocation());
		when(stashReturn.takenFor()).thenReturn(lair);
		tickWith(lair);
		verify(shortestPath).requestPath(PLAYER, spot, List.of(), true, true);
	}

	@Test
	public void theTripToAUnitOnlyReachedThroughTheWildernessMayGoThere()
	{
		EmoteClue lair = emoteClue(STASHUnit.KING_BLACK_DRAGONS_LAIR);
		when(stashReturn.update(any(), any())).thenReturn(lair);
		tickWith(null);
		verify(shortestPath).requestPath(PLAYER, Set.of(lair.getStashUnit().getWorldPoints()), List.of(), true, true);
	}

	@Test
	public void aUnitWhoseWayInChangesIsReachedByItsEntrance()
	{
		EmoteClue barrows = emoteClue(STASHUnit.BARROWS_CHEST);
		assertEquals("in the crypts", Set.of(STASHUnit.BARROWS_CHEST.getWorldPoints()),
			ShortestCluePlugin.unitTiles(barrows, new WorldPoint(3534, 9677, 0)));
		for (STASHUnit unit : STASHUnit.values())
		{
			// Every other unit's emote spot is where the unit is
			EmoteClue clue = emoteClue(unit);
			boolean entrance = ClueDestinations.forClue(clue, null).stream()
				.allMatch(spot -> spot.distanceTo2D(unit.getWorldPoints()[0]) > 64);
			assertEquals(unit.name(), entrance ? ClueDestinations.forClue(clue, null) : StashUnits.tiles(unit),
				ShortestCluePlugin.unitTiles(clue, PLAYER));
		}
	}

	@Test
	public void aFilledUnitIsOutlinedWhenThePathGoesThere()
	{
		EmoteClue iffie = emoteClue(STASHUnit.FINE_CLOTHES_ENTRANCE);
		when(stashUnits.isFilled(iffie.getStashUnit())).thenReturn(true);
		tickWith(iffie);
		verify(shortestPath).requestPath(PLAYER, ClueDestinations.forClue(iffie, null), List.of(), false, false);
		verify(stashOutline, never()).show(eq(iffie.getStashUnit()), any());

		when(config.requireItems()).thenReturn(true);
		tickWith(iffie);
		verify(shortestPath).requestPath(PLAYER, StashUnits.tiles(iffie.getStashUnit()), List.of(), false, true);
		verify(stashOutline).show(iffie.getStashUnit(), "Take out");
	}

	@Test
	@SuppressWarnings("unchecked")
	public void theFullBarrowsSetShortestPathFindsIsBrought()
	{
		EmoteClue barrows = emoteClue(STASHUnit.BARROWS_CHEST);
		when(config.requireItems()).thenReturn(true);
		tickWith(barrows);
		shortestPathFinds(ItemID.BARROWS_VERAC_WEAPON, ItemID.BARROWS_VERAC_HEAD, ItemID.BARROWS_VERAC_BODY,
			ItemID.BARROWS_VERAC_LEGS);
		tickWith(barrows);
		ArgumentCaptor<List<Set<Integer>>> items = ArgumentCaptor.forClass(List.class);
		verify(shortestPath, atLeastOnce()).requestPath(any(), any(), items.capture(), anyBoolean(), anyBoolean());
		assertEquals(4, items.getValue().size());
		assertTrue(items.getValue().stream().anyMatch(group -> group.contains(ItemID.BARROWS_VERAC_WEAPON)));
	}

	@Test
	public void anItemShortestPathDoesNotFindIsNamedByOneOfItsKinds()
	{
		when(config.requireItems()).thenReturn(true);
		tickWith(SPECTRES);
		shortestPathFinds();
		tickWith(SPECTRES);
		verify(shortestPath).requestPath(PLAYER, SPECTRES_STEP.places, List.of(Set.of(ItemID.SLAYER_NOSEPEG)), false, true);
	}

	@Test
	public void shortestPathIsAskedAboutItemsOnceAndAgainWhenItsAnswerMayChange()
	{
		when(config.requireItems()).thenReturn(true);
		tickWith(SPECTRES);
		tickWith(SPECTRES);
		shortestPathFinds(ItemID.SLAYER_NOSEPEG);
		tickWith(SPECTRES);
		verify(shortestPath, times(1)).query(eq("shortestclue-items"), any(), any(), eq(SPECTRES_STEP.items));
		answer("shortestclue-items", Map.of("reason", "CANCELLED"));
		tickWith(SPECTRES);
		verify(shortestPath, times(2)).query(any(), any(), any(), any());
		WidgetLoaded bank = new WidgetLoaded();
		bank.setGroupId(InterfaceID.BANKMAIN);
		plugin.onWidgetLoaded(bank);
		tickWith(SPECTRES);
		verify(shortestPath, times(3)).query(any(), any(), any(), any());
	}

	@Test
	public void kingBlackDragonKeyStepMayPathThroughTheWilderness()
	{
		String step = "Scattered coins and gems fill the floor. The chest you seek is in the north east.";
		tickWith(CrypticClue.forText(step));
		verify(shortestPath).requestPath(PLAYER, KeySteps.STEPS.get(step).npcLocations, List.of(), true, false);
	}

	@Test
	public void noPathIsShownWhileAskingForHotColdRoutes()
	{
		tickWith(clueAt(VARROCK));
		clearInvocations(shortestPath);
		when(config.hotColdHelp()).thenReturn(true);
		carry(ItemID.BEGINNER_DEVICE);
		HotColdClue clue = HotColdClue.forText(HOT_COLD, -1);
		tickWith(clue);
		tickWith(clue);
		verify(shortestPath, times(1)).clearPath();
		verify(shortestPath, never()).requestPath(any(), any(), any(), anyBoolean(), anyBoolean());
	}

	@Test
	public void withTheDeviceCarriedAHotColdClueGoesToItsSpotsNotToWhoGivesIt()
	{
		HotColdClue clue = HotColdClue.forText(HOT_COLD, -1);
		tickWith(clue);
		verify(shortestPath).requestPath(PLAYER, Set.of(clue.getLocations(null)), List.of(), false, false);

		carry(ItemID.BEGINNER_DEVICE);
		tickWith(clue);
		verify(shortestPath).requestPath(PLAYER, spots(clue), List.of(), false, false);
	}

	@Test
	public void theDeviceIsBroughtUnlessShortestPathDoesNotFindIt()
	{
		when(config.requireItems()).thenReturn(true);
		HotColdClue clue = HotColdClue.forText(HOT_COLD, -1);
		List<Set<Integer>> deviceAndSpade = List.of(Set.of(ItemID.BEGINNER_DEVICE), SPADE);

		tickWith(clue);
		verify(shortestPath).requestPath(PLAYER, spots(clue), deviceAndSpade, false, true);

		// Only the other clues' device: off to Reldo
		answer("shortestclue-items", Map.of("missingItems", List.of(List.of(ItemID.BEGINNER_DEVICE))));
		tickWith(clue);
		verify(shortestPath).requestPath(PLAYER, Set.of(clue.getLocations(null)), List.of(SPADE), false, true);

		// It turns out to be in the bank
		clearInvocations(shortestPath);
		WidgetLoaded bank = new WidgetLoaded();
		bank.setGroupId(InterfaceID.BANKMAIN);
		plugin.onWidgetLoaded(bank);
		tickWith(clue);
		answer("shortestclue-items", Map.of("missingItems", List.of()));
		tickWith(clue);
		verify(shortestPath).requestPath(PLAYER, spots(clue), deviceAndSpade, false, true);
	}

	private static Set<WorldPoint> spots(HotColdClue clue)
	{
		return clue.getHotColdSolver().getPossibleLocations().stream()
			.map(HotColdLocation::getWorldPoint).collect(Collectors.toSet());
	}

	@Test
	public void theSpadeIsBroughtFromTheStartAndTheDeviceUntilOneSpotIsLeft()
	{
		when(config.requireItems()).thenReturn(true);
		when(config.hotColdHelp()).thenReturn(true);
		HotColdClue clue = HotColdClue.forText(HOT_COLD, -1);
		// Far from every spot, which leaves them all
		clue.getHotColdSolver().signal(new WorldPoint(1200, 3700, 0), HotColdTemperature.ICE_COLD, null);
		tickWith(clue);
		ArgumentCaptor<String> ids = ArgumentCaptor.forClass(String.class);
		verify(shortestPath, atLeastOnce()).query(ids.capture(), any(), any(), any());
		ids.getAllValues().forEach(id -> hotCold.onPluginMessage(new PluginMessage("shortestpath", "result",
			Map.of("id", id, "path", List.of(PLAYER, VARROCK, new WorldPoint(2757, 3477, 0)), "cost", 9))));
		tickWith(clue);
		verify(shortestPath).requestPath(any(), any(), eq(List.of(Set.of(ItemID.BEGINNER_DEVICE), SPADE)), anyBoolean(), anyBoolean());

		HotColdLocation answer = clue.getHotColdSolver().getPossibleLocations().iterator().next();
		clue.getHotColdSolver().getPossibleLocations().removeIf(spot -> spot != answer);
		tickWith(clue);
		verify(shortestPath).requestPath(PLAYER, Set.of(answer.getWorldPoint()), List.of(SPADE), false, true);
	}
}
