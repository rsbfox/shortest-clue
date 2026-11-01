package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.ScriptEvent;
import net.runelite.api.ScriptID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class StashUnitsTest
{
	private static final STASHUnit UNIT = STASHUnit.FINE_CLOTHES_ENTRANCE;
	private static final STASHUnit SLOT_UNIT = STASHUnit.BARROWS_CHEST;
	private static final STASHUnit NO_RULE_UNIT = STASHUnit.BRITTLE_ISLE;
	private static final int[] INTS = {4, 5, 6};

	private final Client client = mock(Client.class);
	private final ClientThread clientThread = mock(ClientThread.class);
	private final ConfigManager configManager = mock(ConfigManager.class);
	private final StashReturn stashReturn = mock(StashReturn.class);
	private final StashUnits units =
		new StashUnits(client, clientThread, configManager, new Gson(), stashReturn);

	/** What the game's check answers for each unit: built, filled. Other units aren't built. */
	private final Map<Integer, int[]> game = new HashMap<>();
	private int[] stack;

	@Before
	public void before()
	{
		doAnswer(call ->
		{
			Object[] args = call.getArguments();
			assertEquals(ScriptID.WATSON_STASH_UNIT_CHECK, args[0]);
			int[] status = game.getOrDefault((Integer) args[1], new int[]{0, 0});
			boolean withInts = Arrays.equals(new Object[]{4, 5, 6}, Arrays.copyOfRange(args, 2, 5));
			// The real stack is longer, and filled is only known with the chart's ints
			stack = new int[]{status[0], withInts ? status[1] : 0, 99};
			return null;
		}).when(client).runScript(any());
		when(client.getIntStack()).thenAnswer(call -> stack);

		EnumComposition slots = mock(EnumComposition.class);
		when(slots.getIntValue(anyInt())).thenReturn(-1);
		when(slots.getIntValue(SLOT_UNIT.getObjectId())).thenReturn(3);
		when(client.getEnum(StashUnits.SLOT_ENUM)).thenReturn(slots);
		slotsArrived(true);
	}

	private void slotsArrived(boolean arrived)
	{
		when(client.getItemContainer(InventoryID.HH_INV)).thenReturn(arrived ? mock(ItemContainer.class) : null);
	}

	private void game(STASHUnit unit, int built, int filled)
	{
		game.put(unit.getObjectId(), new int[]{built, filled});
	}

	/** The chart's script starts; the read it asked for runs after it. */
	private void openChart(int scriptId)
	{
		ScriptEvent scriptEvent = mock(ScriptEvent.class);
		when(scriptEvent.getArguments()).thenReturn(new Object[]{scriptId, INTS[0], INTS[1], INTS[2]});
		ScriptPreFired event = new ScriptPreFired(scriptId);
		event.setScriptEvent(scriptEvent);
		clearInvocations(client, clientThread);
		units.onScriptPreFired(event);
		verify(client, never()).runScript(any());

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(clientThread).invokeLater(later.capture());
		later.getValue().run();
	}

	@Test
	public void theChartTellsWhatIsFilled()
	{
		for (int scriptId : new int[]{StashUnits.CHART_SCRIPT, StashUnits.CHART_REDRAW_SCRIPT})
		{
			game(UNIT, 1, 1);
			openChart(scriptId);
			assertTrue(units.isFilled(UNIT));
			assertFalse(units.isUnknown(UNIT));

			game(UNIT, 1, 0);
			openChart(scriptId);
			assertFalse(units.isFilled(UNIT));
			assertFalse(units.isUnknown(UNIT));
		}
	}

	@Test
	public void onlyABuiltUnitIsUnknownBeforeTheChart()
	{
		assertFalse(units.isUnknown(UNIT));
		game(UNIT, 1, 1);
		assertTrue(units.isUnknown(UNIT));
		assertFalse(units.isFilled(UNIT));
	}

	@Test
	public void aSlotUnitIsntEmptyUntilTheSlotsArrive()
	{
		slotsArrived(false);
		game(SLOT_UNIT, 1, 0);
		game(UNIT, 1, 0);
		openChart(StashUnits.CHART_SCRIPT);
		assertTrue(units.isUnknown(SLOT_UNIT));
		assertFalse("not a slot unit", units.isUnknown(UNIT));

		game(SLOT_UNIT, 1, 1);
		openChart(StashUnits.CHART_SCRIPT);
		assertTrue("filled by its bit", units.isFilled(SLOT_UNIT));

		slotsArrived(true);
		game(SLOT_UNIT, 1, 0);
		openChart(StashUnits.CHART_REDRAW_SCRIPT);
		assertFalse(units.isFilled(SLOT_UNIT));
		assertFalse(units.isUnknown(SLOT_UNIT));
	}

	@Test
	public void puttingItemsInFillsBrittleIsleAndTheChartLeavesItFilled()
	{
		standAt(NO_RULE_UNIT.getWorldPoints()[0]);
		message(ChatMessageType.GAMEMESSAGE, StashUnits.DEPOSITED);
		assertTrue(units.isFilled(NO_RULE_UNIT));
		openChart(StashUnits.CHART_SCRIPT);
		assertTrue(units.isFilled(NO_RULE_UNIT));
	}

	@Test
	public void theGamesMessagesTellWhatTheUnitHolds()
	{
		standAt(UNIT.getWorldPoints()[0].dx(1));
		message(ChatMessageType.SPAM, StashUnits.DEPOSITED);
		assertTrue(units.isFilled(UNIT));

		// Dropping, eating or picking something up next to the unit tells nothing
		carry(new Item(1, 1));
		units.onGameTick(new GameTick());
		carry();
		units.onGameTick(new GameTick());
		assertTrue(units.isFilled(UNIT));
		message(ChatMessageType.PUBLICCHAT, StashUnits.WITHDREW);
		assertTrue("someone saying it", units.isFilled(UNIT));

		message(ChatMessageType.GAMEMESSAGE, StashUnits.WITHDREW);
		assertFalse(units.isFilled(UNIT));
	}

	@Test
	public void itemsTakenOutAreToBePutBack()
	{
		standAt(UNIT.getWorldPoints()[0]);
		carry(new Item(995, 5));
		units.onGameTick(new GameTick());
		message(ChatMessageType.GAMEMESSAGE, StashUnits.WITHDREW);
		carry(new Item(995, 5), new Item(1949, 1));
		units.onGameTick(new GameTick());
		verify(stashReturn).tookOut(UNIT, Map.of(1949, 1));

		// Only those: a later pickup isn't the unit's
		carry(new Item(995, 5), new Item(1949, 1), new Item(526, 1));
		units.onGameTick(new GameTick());
		verify(stashReturn, times(1)).tookOut(any(), any());
	}

	@Test
	public void itemsTakenOutMayComeATickAfterTheMessage()
	{
		standAt(UNIT.getWorldPoints()[0]);
		carry();
		message(ChatMessageType.GAMEMESSAGE, StashUnits.WITHDREW);
		units.onGameTick(new GameTick());
		when(client.getTickCount()).thenReturn(1);
		carry(new Item(1949, 1));
		units.onGameTick(new GameTick());
		verify(stashReturn).tookOut(UNIT, Map.of(1949, 1));
	}

	@Test
	public void searchingAnEmptyUnitTellsItsEmpty()
	{
		game(UNIT, 1, 0);
		standAt(UNIT.getWorldPoints()[0]);
		assertTrue(units.isUnknown(UNIT));

		message(ChatMessageType.GAMEMESSAGE, "You need all of the required items in order to store them here.<br>Keep an "
			+ "eye out for messages you may receive around the world, they may indicate what you need.");
		assertFalse(units.isUnknown(UNIT));
		assertFalse(units.isFilled(UNIT));
	}

	private void standAt(WorldPoint point)
	{
		Player player = mock(Player.class);
		when(player.getWorldLocation()).thenReturn(point);
		when(client.getLocalPlayer()).thenReturn(player);
	}

	private void carry(Item... items)
	{
		ItemContainer inventory = mock(ItemContainer.class);
		when(inventory.getItems()).thenReturn(items);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inventory);
	}

	private void message(ChatMessageType type, String text)
	{
		ChatMessage message = new ChatMessage();
		message.setType(type);
		message.setMessage(text);
		units.onChatMessage(message);
	}

	@Test
	public void unitsAreRememberedPerAccount()
	{
		standAt(UNIT.getWorldPoints()[0]);
		message(ChatMessageType.GAMEMESSAGE, StashUnits.DEPOSITED);
		ArgumentCaptor<String> saved = ArgumentCaptor.forClass(String.class);
		verify(configManager).setRSProfileConfiguration(any(), any(), saved.capture());

		units.load();
		assertFalse("another account", units.isFilled(UNIT));
		when(configManager.getRSProfileConfiguration(any(), any())).thenReturn(saved.getValue());
		units.load();
		assertTrue(units.isFilled(UNIT));
	}

	@Test
	public void onlyTheUnitNextToThePlayerIsMeant()
	{
		WorldPoint at = UNIT.getWorldPoints()[0];
		assertEquals(UNIT, StashUnits.unitAt(at.dx(2).dy(-2)));
		assertNull(StashUnits.unitAt(at.dx(-3)));
		assertNull("another plane", StashUnits.unitAt(at.dz(1)));
	}

	@Test
	public void noTwoUnitsAreNextToTheSameTile()
	{
		for (STASHUnit a : STASHUnit.values())
		{
			for (STASHUnit b : STASHUnit.values())
			{
				for (WorldPoint at : a.getWorldPoints())
				{
					for (WorldPoint other : b.getWorldPoints())
					{
						assertTrue(a + " and " + b, a == b || at.distanceTo2D(other) > 5);
					}
				}
			}
		}
	}
}
