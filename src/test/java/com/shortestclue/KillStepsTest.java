package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Set;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.CrypticClue;
import net.runelite.client.plugins.cluescrolls.clues.SkillChallengeClue;
import org.junit.Test;

public class KillStepsTest
{
	private static final CrypticClue SPIRIT = CrypticClue.forText(KillSteps.BARBARIAN_SPIRIT_STEP);
	private static final Set<Integer> BONES = Set.of(ItemID.BRUT_BARBARIAN_BONES_BAD);

	private final KillSteps killSteps = new KillSteps();

	@Test
	public void everyKillStepIsARuneLiteClue()
	{
		KillSteps.STEPS.forEach((text, step) ->
		{
			ClueScroll clue = clue(text);
			assertSame(step, killSteps.current(clue, Set.of()));
			assertFalse("no monster to outline: " + text, step.npcIds.isEmpty());
			step.items.forEach(group -> assertFalse(text, group.isEmpty()));
			if (clue instanceof CrypticClue)
			{
				assertEquals("RuneLite's place or ours: " + text, step.places.isEmpty(), ((CrypticClue) clue).getLocation(null) != null);
			}
		});
	}

	@Test
	public void everySlayerHelmetProtectsTheNose()
	{
		assertTrue(KillSteps.STEPS.get("You'll have to plug your nose if you use this source of herbs.").items.get(0)
			.contains(ItemID.SLAYER_HELM_I_ARAXYTE));
	}

	@Test
	public void theBarbarianSpiritIsKilledAtThePyreOnceTheBonesAreBurned()
	{
		assertNull(SPIRIT.getLocation(null));
		assertSame(KillSteps.GET_BONES, killSteps.current(SPIRIT, Set.of()));
		assertSame(KillSteps.BURN_BONES, killSteps.current(SPIRIT, BONES));
		for (int tick = 0; tick < KillSteps.BARBARIAN_SPIRIT_TICKS; tick++)
		{
			assertSame(KillSteps.KILL_SPIRIT, killSteps.current(SPIRIT, Set.of()));
		}
		assertSame("the spirit's time is up", KillSteps.GET_BONES, killSteps.current(SPIRIT, Set.of()));

		// Another step forgets the burned bones
		killSteps.current(SPIRIT, BONES);
		assertNull(killSteps.current(null, Set.of()));
		assertSame(KillSteps.GET_BONES, killSteps.current(SPIRIT, Set.of()));
	}

	@Test
	public void aCompletedOrOtherSherlockChallengeHasNoKill()
	{
		// The game strikes the challenge through once it's completed
		assertNull(killSteps.current(SkillChallengeClue.forText("", "<str>slay a dust devil.</str>"), Set.of()));
		assertNull(killSteps.current(clue("angle for an anglerfish whilst sporting the finest fishing gear."), Set.of()));
	}

	/** RuneLite's clue for this text: a cryptic clue, or Sherlock's challenge not completed yet. */
	private static ClueScroll clue(String text)
	{
		ClueScroll clue = CrypticClue.forText(text);
		clue = clue == null ? SkillChallengeClue.forText(text, "") : clue;
		assertNotNull("No RuneLite clue has this text: " + text, clue);
		return clue;
	}
}
