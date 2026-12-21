package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.ParamID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import org.junit.Before;
import org.junit.Test;

public class StashReturnTest
{
	private static final STASHUnit UNIT = STASHUnit.FINE_CLOTHES_ENTRANCE;
	private static final int CLUE_ITEM = 100;

	private static final EmoteClue STEP = EmoteClue.forText("Cheer at Iffie Nitter. Equip a chef hat and a red cape.");
	private static final ClueScroll OTHER = CrypticClue.builder().text("test clue").build();
	private static final Set<Integer> OUTFIT = Set.of(ItemID.CHEFS_HAT, ItemID.RED_CAPE);

	private final Client client = mock(Client.class);
	private final ConfigManager configManager = mock(ConfigManager.class);
	private final ShortestClueConfig config = mock(ShortestClueConfig.class);
	private final StashReturn stashReturn = new StashReturn(client, configManager, config);
	private Set<Integer> carried = OUTFIT;

	/** On the step, with its items just taken out of the unit. */
	@Before
	public void takeOut()
	{
		when(config.remindStashPutBack()).thenReturn(true);
		ItemComposition clueItem = mock(ItemComposition.class);
		when(clueItem.getIntValue(ParamID.CLUE_SCROLL)).thenReturn(1);
		when(client.getItemDefinition(CLUE_ITEM)).thenReturn(clueItem);
		// The account's saved step, kept as the real settings do
		Map<String, Object> saved = new HashMap<>();
		doAnswer(call -> saved.put(call.getArgument(1), call.getArgument(2)))
			.when(configManager).setRSProfileConfiguration(any(), any(), any());
		when(configManager.getRSProfileConfiguration(any(), any())).thenAnswer(call -> saved.get(call.<String>getArgument(1)));
		when(configManager.getRSProfileConfiguration(any(), any(), any())).thenAnswer(call -> saved.get(call.<String>getArgument(1)));

		assertNull(update(STEP));
		stashReturn.tookOut(UNIT);
		assertNull("still on the step", update(STEP));
	}

	private EmoteClue update(ClueScroll clue)
	{
		return stashReturn.update(clue, carried);
	}

	private void logOutAndIn()
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(GameState.LOGIN_SCREEN);
		stashReturn.onGameStateChanged(event);
		stashReturn.load();
	}

	private void read()
	{
		MenuOptionClicked click = mock(MenuOptionClicked.class);
		when(click.getMenuOption()).thenReturn("Read");
		when(click.getItemId()).thenReturn(CLUE_ITEM);
		stashReturn.onMenuOptionClicked(click);
	}

	@Test
	public void theItemsGoBackOnceTheStepIsDone()
	{
		assertEquals("the clue is finished", STEP, update(null));
		assertEquals("another step", STEP, update(OTHER));
	}

	@Test
	public void loggingOutMidStepDoesNotEndIt()
	{
		logOutAndIn();
		assertNull("no clue known yet", update(null));
		read();
		assertNull(update(STEP));
		assertEquals("the reminder is still there", STEP, update(null));
	}

	@Test
	public void loggingOutOnTheWayBackKeepsTheTrip()
	{
		assertEquals(STEP, update(null));
		logOutAndIn();
		assertEquals(STEP, update(null));
	}

	@Test
	public void readingTheSameClueAgainKeepsTheReminder()
	{
		// The clue was banked, which looks like the end of the step
		assertEquals(STEP, update(null));
		read();
		assertNull(update(STEP));
		assertEquals(STEP, update(null));
	}

	@Test
	public void readingAnotherClueSkipsTheTrip()
	{
		assertEquals(STEP, update(null));
		read();
		assertNull(update(OTHER));
		assertNull("for good", update(null));
	}

	@Test
	public void bankingTheItemsPausesTheTrip()
	{
		assertEquals(STEP, update(null));
		carried = Set.of();
		assertNull(update(null));
		carried = OUTFIT;
		assertEquals(STEP, update(null));
	}

	@Test
	public void thePyramidPlunderRobesGoBackWithoutTheSceptre()
	{
		EmoteClue plunder = PathLifecycleTest.emoteClue(STASHUnit._7TH_CHAMBER_OF_JALSAVRAH);
		carried = Set.of(ItemID.ROGUETRADER_MENAPHITE_HAT, ItemID.ROGUETRADER_MENAPHITE_TOP, ItemID.ROGUETRADER_MENAPHITE_LEGS);
		update(plunder);
		stashReturn.tookOut(plunder.getStashUnit());
		assertNull(update(plunder));
		assertEquals(plunder, update(null));

		carried = Set.of(ItemID.PHARAOHS_SCEPTRE);
		assertNull(update(null));
	}

	@Test
	public void readingAnotherClueEndsTheTripWithTheItemsBankedToo()
	{
		assertEquals(STEP, update(null));
		carried = Set.of();
		read();
		assertNull(update(OTHER));
		carried = OUTFIT;
		assertNull(update(OTHER));
	}

	@Test
	public void puttingTheItemsBackEndsTheTrip()
	{
		assertEquals(STEP, update(null));
		stashReturn.filled(UNIT);
		assertNull(update(null));
	}

	@Test
	public void readingAMasterCluesNextStepIsWhatEndsThisOne()
	{
		// The scroll stays the same item, so the step is still the known one until the next is read
		read();
		assertEquals(STEP, update(OTHER));
	}

	@Test
	public void onlyTheUnitOfTheStepCounts()
	{
		stashReturn.filled(UNIT);
		update(STEP);
		stashReturn.tookOut(STASHUnit.BARROWS_CHEST);
		assertNull(update(null));
	}

	@Test
	public void noReminderWhenTurnedOff()
	{
		when(config.remindStashPutBack()).thenReturn(false);
		assertNull(update(null));
	}
}
