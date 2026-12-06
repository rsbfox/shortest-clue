package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.mockito.ArgumentCaptor;

/**
 * Every clue situation with two of Shortest Clue's behaviour settings in all 4 on/off combinations: what is asked of
 * Shortest Path follows "Require items", and neither setting changes anything else.
 */
@RunWith(Parameterized.class)
public class SettingsTest
{
	private static final String DIG = "Dig where only the skilled, the wealthy, or the brave can choose not to visit again.";
	private static final String SPECTRES = "You'll have to plug your nose if you use this source of herbs.";
	private static final String IFFIE = "Cheer at Iffie Nitter. Equip a chef hat and a red cape.";
	private static final String KEY_STEP = "Probably filled with wizards socks.";

	@Parameterized.Parameters(name = "requireItems={0} clearPathOnClueLost={1}")
	public static Collection<Object[]> settings()
	{
		List<Object[]> all = new ArrayList<>();
		for (int bits = 0; bits < 4; bits++)
		{
			all.add(new Object[]{(bits & 1) != 0, (bits & 2) != 0});
		}
		return all;
	}

	private final boolean requireItems;
	/** The plugin among mocked RuneLite services. */
	private final PathLifecycleTest game = new PathLifecycleTest();

	public SettingsTest(boolean requireItems, boolean clearPathOnClueLost)
	{
		this.requireItems = requireItems;
		game.setUp();
		when(game.config.requireItems()).thenReturn(requireItems);
		when(game.config.clearPathOnClueLost()).thenReturn(clearPathOnClueLost);
	}

	@Test
	public void digStepAsksForASpadeOnlyWithRequireItems()
	{
		CrypticClue clue = CrypticClue.forText(DIG);
		assertTrue(clue.isRequiresSpade());
		assertEquals(requireItems ? List.of(Set.of(ItemID.SPADE, ItemID.EASTER23_SPADE)) : List.of(),
			requiredItems(clue, Set.of(clue.getLocation(null))));
	}

	@Test
	public void killStepAsksForItsItemsOnlyWithRequireItemsAndOnlyWhenNotCarried()
	{
		CrypticClue clue = CrypticClue.forText(SPECTRES);
		// The places and the outlines don't depend on the setting
		KillSteps.KillStep step = KillSteps.STEPS.get(SPECTRES);
		assertEquals(requireItems ? step.items : List.of(), requiredItems(clue, step.places));
		verify(game.killOutlines).show(step.npcIds);
		game.carry(ItemID.SLAYER_NOSEPEG);
		assertEquals(List.of(), requiredItems(clue, step.places));
	}

	@Test
	public void emoteStepAsksForItsItemsOnlyWithRequireItems()
	{
		EmoteClue clue = EmoteClue.forText(IFFIE);
		assertNotNull(clue);
		List<Set<Integer>> asked = requiredItems(clue, ClueDestinations.forClue(clue, null));
		if (requireItems)
		{
			assertEquals("a chef's hat and a red cape", 2, asked.size());
			assertTrue(asked.get(0).contains(ItemID.CHEFS_HAT) || asked.get(1).contains(ItemID.CHEFS_HAT));
		}
		else
		{
			assertEquals(List.of(), asked);
		}
	}

	@Test
	public void keyStepGoesToTheNpcWhateverTheSettings()
	{
		CrypticClue clue = CrypticClue.forText(KEY_STEP);
		KeySteps.KeyStep step = KeySteps.STEPS.get(KEY_STEP);
		assertEquals(List.of(), requiredItems(clue, step.npcLocations));
		game.carry(step.keyItemId);
		assertEquals(List.of(), requiredItems(clue, Set.of(clue.getLocation(null))));
	}

	/** The items Shortest Path is asked for on the way to these places. */
	@SuppressWarnings("unchecked")
	private List<Set<Integer>> requiredItems(ClueScroll clue, Set<WorldPoint> places)
	{
		game.tickWith(clue);
		ArgumentCaptor<List<Set<Integer>>> items = ArgumentCaptor.forClass(List.class);
		verify(game.shortestPath, atLeastOnce()).requestPath(any(), eq(places), items.capture(), anyBoolean(), anyBoolean());
		return items.getValue();
	}
}
