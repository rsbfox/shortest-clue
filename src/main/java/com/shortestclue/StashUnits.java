package com.shortestclue;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.ScriptID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;

/**
 * Which STASH units are filled, remembered per account, since the game keeps no var for it. The newest news wins,
 * from the STASH chart (Watson's noticeboard opens it too) and the game's messages when the player searches a unit,
 * puts a clue's items in it or takes them out. Client thread.
 */
public class StashUnits
{
	private static final String CONFIG_GROUP = "shortestclue";
	private static final String CONFIG_KEY = "stashUnits";

	// The STASH chart's client scripts and enums, which RuneLite has no names for
	/** Run by the server when the chart opens; its three ints hold most units' filled bits. */
	static final int CHART_SCRIPT = 1475;
	/** The chart redrawing when a STASH varp or inventory changes, with the same three ints. */
	static final int CHART_REDRAW_SCRIPT = 1476;
	/** Unit -> a slot of inventory {@link InventoryID#HH_INV}, packed: filled when the slot holds an item. */
	static final int SLOT_ENUM = 1525;

	/**
	 * The chart never shows the Brittle Isle unit as filled (OSRS Wiki, STASH), so its "empty" isn't believed, nor
	 * its "not built": the game's check says both for a unit it has no rule for.
	 */
	private static final STASHUnit CHART_NEVER_FILLED = STASHUnit.BRITTLE_ISLE;

	// The game's messages, the ones RuneLite's clue plugin goes by too
	static final String DEPOSITED = "You deposit your items into the STASH unit.";
	static final String WITHDREW = "You withdraw your items from the STASH unit.";
	/** Searching an empty unit without all of its items; the message goes on after this. */
	static final String EMPTY = "You need all of the required items in order to store them here.";
	/** The unit a message is about is this near the player; no two units are within 5 tiles of each other. */
	private static final int UNIT_DISTANCE = 2;

	static final WorldPoint SWAMP_CAVES_UNIT = new WorldPoint(3167, 9570, 0);

	private final Client client;
	private final ClientThread clientThread;
	private final ConfigManager configManager;
	private final Gson gson;
	private final StashReturn stashReturn;

	/**
	 * Unit -> filled (true) or empty (false); units not in it aren't known. By object id, as RuneLite's names change.
	 */
	private Map<Integer, Boolean> filled = new HashMap<>();

	@Inject
	StashUnits(Client client, ClientThread clientThread, ConfigManager configManager, Gson gson, StashReturn stashReturn)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.configManager = configManager;
		this.gson = gson;
		this.stashReturn = stashReturn;
	}

	/**
	 * Where the unit is. Of the two in the Lumbridge Swamp Caves, only the one by the clue's emote spot counts.
	 */
	static Set<WorldPoint> tiles(STASHUnit unit)
	{
		return unit == STASHUnit.LUMBRIDGE_SWAMP_CAVES ? Set.of(SWAMP_CAVES_UNIT) : Set.of(unit.getWorldPoints());
	}

	/**
	 * True if the unit is known to hold its clue's items.
	 */
	public boolean isFilled(STASHUnit unit)
	{
		return unit != null && filled.getOrDefault(unit.getObjectId(), false);
	}

	/**
	 * True if the unit is built but not known to be filled or empty, and the STASH chart can tell.
	 */
	public boolean isUnknown(STASHUnit unit)
	{
		return unit != null && unit != CHART_NEVER_FILLED && !filled.containsKey(unit.getObjectId())
			&& status(unit, 0, 0, 0)[0] == 1;
	}

	/**
	 * Loads the logged-in account's units.
	 */
	public void load()
	{
		String saved = configManager.getRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY);
		filled = saved == null ? new HashMap<>() : gson.fromJson(saved, new TypeToken<HashMap<Integer, Boolean>>() {}.getType());
	}

	@Subscribe
	public void onRuneScapeProfileChanged(final RuneScapeProfileChanged event)
	{
		load();
	}

	/**
	 * The game says when a clue's items went in or came out of the unit next to the player, or that it's empty.
	 */
	@Subscribe
	public void onChatMessage(final ChatMessage event)
	{
		if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
		{
			return;
		}
		boolean deposited = DEPOSITED.equals(event.getMessage());
		boolean withdrew = WITHDREW.equals(event.getMessage());
		if (!deposited && !withdrew && !event.getMessage().startsWith(EMPTY))
		{
			return;
		}
		STASHUnit unit = unitAt(client.getLocalPlayer().getWorldLocation());
		if (unit != null)
		{
			news(unit, deposited);
			if (withdrew)
			{
				stashReturn.tookOut(unit);
			}
		}
	}

	/**
	 * The STASH chart opened or redrew: it tells every unit at once.
	 */
	@Subscribe
	public void onScriptPreFired(final ScriptPreFired event)
	{
		if ((event.getScriptId() != CHART_SCRIPT && event.getScriptId() != CHART_REDRAW_SCRIPT)
			|| event.getScriptEvent() == null)
		{
			return;
		}

		// The script's own id comes first, then its arguments
		Object[] arguments = event.getScriptEvent().getArguments();
		// A script can't run inside another one, so the game's check waits until the chart's is done
		clientThread.invokeLater(() -> readChart((int) arguments[1], (int) arguments[2], (int) arguments[3]));
	}

	/**
	 * Asks the game about every unit, with the three ints of the chart.
	 */
	private void readChart(int int1, int int2, int int3)
	{
		boolean slotsMissing = client.getItemContainer(InventoryID.HH_INV) == null;
		EnumComposition slots = client.getEnum(SLOT_ENUM);
		for (STASHUnit unit : STASHUnit.values())
		{
			int[] status = status(unit, int1, int2, int3);
			// Until its inventory arrives, the game's check says empty for a built unit with a slot
			boolean notKnown = unit == CHART_NEVER_FILLED
				|| slotsMissing && status[0] == 1 && slots.getIntValue(unit.getObjectId()) != -1;
			if (status[1] == 1 || !notKnown)
			{
				news(unit, status[1] == 1);
			}
		}
	}

	/**
	 * The game's own check of a unit, the one the STASH chart uses: whether it's built, then whether it's filled
	 * (1 or 0). Filled needs the chart's three ints.
	 */
	private int[] status(STASHUnit unit, int int1, int int2, int int3)
	{
		client.runScript(ScriptID.WATSON_STASH_UNIT_CHECK, unit.getObjectId(), int1, int2, int3);
		int[] stack = client.getIntStack();
		return new int[]{stack[0], stack[1]};
	}

	/**
	 * The unit the player stands next to, or null.
	 */
	static STASHUnit unitAt(WorldPoint player)
	{
		for (STASHUnit unit : STASHUnit.values())
		{
			for (WorldPoint point : unit.getWorldPoints())
			{
				if (player.distanceTo(point) <= UNIT_DISTANCE)
				{
					return unit;
				}
			}
		}
		return null;
	}

	private void news(STASHUnit unit, boolean isFilled)
	{
		if (isFilled)
		{
			stashReturn.filled(unit);
		}
		if (Boolean.valueOf(isFilled).equals(filled.put(unit.getObjectId(), isFilled)))
		{
			return;
		}
		configManager.setRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY, gson.toJson(filled));
	}
}
