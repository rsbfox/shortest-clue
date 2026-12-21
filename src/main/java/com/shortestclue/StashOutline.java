package com.shortestclue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

/**
 * Outlines the STASH unit to take the emote clue's items out of, or to put the last clue's items back in.
 * Client thread.
 */
class StashOutline extends Overlay
{
	private static final int OUTLINE_WIDTH = 2;
	/** How high above the unit's base its text sits. */
	private static final int TEXT_HEIGHT = 150;
	static final String PUT_AWAY = "Put away";
	static final String TAKE_OUT = "Take out";

	private final Client client;
	private final ModelOutlineRenderer modelOutlineRenderer;
	private final ShortestClueConfig config;

	/** The unit to outline, or null. */
	private STASHUnit unit;
	/** The text above it. */
	private String text;

	@Inject
	StashOutline(Client client, ModelOutlineRenderer modelOutlineRenderer, ShortestClueConfig config)
	{
		this.client = client;
		this.modelOutlineRenderer = modelOutlineRenderer;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	/** Outlines this unit from now on, with this text above it, or none (null). */
	void show(STASHUnit unit, String text)
	{
		this.unit = unit;
		this.text = text;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		GameObject object = unit == null ? null : objectOf(unit);
		if (object != null)
		{
			Color color = config.highlightColor();
			modelOutlineRenderer.drawOutline(object, OUTLINE_WIDTH, color, 0);
			Point textPoint = object.getCanvasTextLocation(graphics, text, TEXT_HEIGHT);
			if (textPoint != null)
			{
				OverlayUtil.renderTextLocation(graphics, textPoint, text, color);
			}
		}
		return null;
	}

	/** The unit in the scene, or null when it's out of sight. */
	private GameObject objectOf(STASHUnit unit)
	{
		WorldView view = client.getTopLevelWorldView();
		for (WorldPoint tile : StashUnits.tiles(unit))
		{
			LocalPoint local = LocalPoint.fromWorld(view, tile);
			if (local == null || tile.getPlane() != view.getPlane())
			{
				continue;
			}
			for (GameObject object : view.getScene().getTiles()[tile.getPlane()][local.getSceneX()][local.getSceneY()].getGameObjects())
			{
				if (object != null && object.getId() == unit.getObjectId())
				{
					return object;
				}
			}
		}
		return null;
	}
}
