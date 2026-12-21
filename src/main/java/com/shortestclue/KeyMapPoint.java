package com.shortestclue;

import java.awt.image.BufferedImage;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;

/**
 * A key step's key on the world map, where the NPC that drops it is.
 */
class KeyMapPoint extends WorldMapPoint
{
	KeyMapPoint(WorldPoint worldPoint, BufferedImage keyImage)
	{
		super(worldPoint, keyImage);
		setName("Shortest Clue");
		setTooltip("Get the key here");
		setSnapToEdge(true);
		setJumpOnClick(true);
	}
}
