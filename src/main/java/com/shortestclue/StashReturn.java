package com.shortestclue;

import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ParamID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.plugins.cluescrolls.clues.ClueScroll;
import net.runelite.client.plugins.cluescrolls.clues.EmoteClue;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;

/**
 * Brings the player back to put an emote clue's items in its STASH unit. Once the clue step they were taken out for
 * is done (another step, or no clue), the path goes to the unit first while the player carries what the clue asks
 * for, wherever the player is. Banking or dropping an item pauses the trip; reading another clue ends it. Remembered
 * per account. Client thread.
 */
@Singleton
public class StashReturn
{
	private static final String CONFIG_GROUP = "shortestclue";
	private static final String CLUE_KEY = "stashTakenFor";
	private static final String DONE_KEY = "stashStepDone";

	private final Client client;
	private final ConfigManager configManager;
	private final ShortestClueConfig config;

	/** The emote clue whose items were taken out of its unit, or null; and whether that step is done. */
	private EmoteClue takenFor;
	private boolean done;

	/** The clue on the last tick; null when none was known, also after logging in. */
	private ClueScroll clue;

	/** Whether a clue was read since the step was done, before it's known which clue it is. */
	private boolean readClue;

	@Inject
	StashReturn(Client client, ConfigManager configManager, ShortestClueConfig config)
	{
		this.client = client;
		this.configManager = configManager;
		this.config = config;
	}

	/**
	 * Loads the logged-in account's items to put back.
	 */
	public void load()
	{
		takenFor = EmoteClue.forText(configManager.getRSProfileConfiguration(CONFIG_GROUP, CLUE_KEY));
		done = Boolean.TRUE.equals(configManager.getRSProfileConfiguration(CONFIG_GROUP, DONE_KEY, Boolean.class));
		clue = null;
		readClue = false;
	}

	@Subscribe
	public void onRuneScapeProfileChanged(final RuneScapeProfileChanged event)
	{
		load();
	}

	/**
	 * RuneLite forgets the clue on logging out, which doesn't mean the step is done.
	 */
	@Subscribe
	public void onGameStateChanged(final GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			clue = null;
		}
	}

	/**
	 * Items came out of a unit. Taken out for the clue step that uses it, they're to be put back once it's done.
	 */
	void tookOut(STASHUnit unit)
	{
		if (clue instanceof EmoteClue && ((EmoteClue) clue).getStashUnit() == unit)
		{
			save((EmoteClue) clue, false);
		}
	}

	/**
	 * A unit was found filled: items taken out of it are back.
	 */
	void filled(STASHUnit unit)
	{
		if (takenFor != null && takenFor.getStashUnit() == unit)
		{
			save(null, false);
		}
	}

	/** The emote clue whose items were taken out of its unit and aren't back yet, or null. */
	EmoteClue takenFor()
	{
		return takenFor;
	}

	/**
	 * Each tick, with the current clue: the emote clue whose items to put back first, or null.
	 */
	public EmoteClue update(ClueScroll clue, Set<Integer> carried)
	{
		ClueScroll before = this.clue;
		this.clue = clue;
		if (takenFor == null)
		{
			return null;
		}

		// Done when the step goes away or another one is known; no clue known after logging in tells nothing
		boolean nowDone = clue != takenFor && (done || before == takenFor || clue != null);
		if (nowDone != done)
		{
			save(takenFor, nowDone);
			readClue = false;
		}
		if (readClue && clue != null)
		{
			readClue = false;
			save(null, false);
			return null;
		}
		// The Pyramid Plunder unit takes its robes without the sceptre too
		boolean carriesItems = ClueItems.missing(ClueItems.sets(takenFor), carried, Set.of()).stream()
			.allMatch(item -> item.contains(ItemID.PHARAOHS_SCEPTRE));
		return done && config.remindStashPutBack() && carriesItems ? takenFor : null;
	}

	/**
	 * Once the step is done, reading a clue means the player has moved on to it, once it's known to be another one.
	 */
	@Subscribe
	public void onMenuOptionClicked(final MenuOptionClicked event)
	{
		if (takenFor != null && done && "Read".equals(event.getMenuOption()) && isClue(event.getItemId()))
		{
			readClue = true;
		}
	}

	private boolean isClue(int itemId)
	{
		// The same test RuneLite's clue plugin uses for clue scroll items
		return itemId > 0 && client.getItemDefinition(itemId).getIntValue(ParamID.CLUE_SCROLL) != -1;
	}

	private void save(EmoteClue takenFor, boolean done)
	{
		this.takenFor = takenFor;
		this.done = done;
		configManager.setRSProfileConfiguration(CONFIG_GROUP, CLUE_KEY, takenFor == null ? "" : takenFor.getText());
		configManager.setRSProfileConfiguration(CONFIG_GROUP, DONE_KEY, done);
	}
}
