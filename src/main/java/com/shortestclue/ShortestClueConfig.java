package com.shortestclue;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("shortestclue")
public interface ShortestClueConfig extends Config
{
	@ConfigItem(
		keyName = "clearPathOnClueLost",
		name = "Clear path when clue lost",
		description = "Clears the displayed path when the active clue disappears<br>"
			+ "(e.g. the clue scroll is stored or the step is completed).",
		position = 0
	)
	default boolean clearPathOnClueLost()
	{
		return true;
	}

	@ConfigItem(
		keyName = "requireItems",
		name = "Require items",
		description = "Asks Shortest Path to bring items needed for the<br>"
			+ "clue step, visiting a bank or STASH unit when<br>"
			+ "necessary. Off: paths straight to the clue step.",
		position = 1
	)
	default boolean requireItems()
	{
		return true;
	}

	@ConfigItem(
		keyName = "remindStashPutBack",
		name = "Remind to put STASH items back",
		description = "After an emote step with items from its STASH<br>"
			+ "unit, paths back to put them away, wherever<br>"
			+ "you are. Reading a new clue skips it.",
		position = 2
	)
	default boolean remindStashPutBack()
	{
		return true;
	}

	@ConfigItem(
		keyName = "askStashCheck",
		name = "Watson reminder",
		description = "Shows a box asking you to read the STASH<br>"
			+ "chart (or Watson's noticeboard) when it isn't<br>"
			+ "known whether a STASH unit holds the items.<br>"
			+ "Needs Require items.",
		position = 3
	)
	default boolean askStashCheck()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "highlightColor",
		name = "Highlight color",
		description = "Color of the outlines on monsters to kill and<br>"
			+ "on the STASH unit to visit.",
		position = 4
	)
	default Color highlightColor()
	{
		return new Color(0, 200, 255);
	}

	@ConfigItem(
		keyName = "hotColdHelp",
		name = "Hot/cold clue help",
		description = "On hot/cold clues, marks the tile to feel the<br>"
			+ "strange device on next and paths to it. Off: the<br>"
			+ "path goes to the nearest spot still possible.",
		position = 5
	)
	default boolean hotColdHelp()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "feelTileColor",
		name = "Feel tile color",
		description = "Color of the hot/cold Feel tile.",
		position = 6
	)
	default Color feelTileColor()
	{
		return new Color(0, 200, 255);
	}
}
