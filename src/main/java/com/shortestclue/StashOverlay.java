package com.shortestclue;

import static net.runelite.api.MenuAction.RUNELITE_OVERLAY_CONFIG;
import static net.runelite.client.ui.overlay.OverlayManager.OPTION_CONFIGURE;

import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/**
 * Asks the player to read the STASH chart when it isn't known whether the emote clue's STASH unit holds its items.
 */
class StashOverlay extends OverlayPanel
{
	private final ShortestCluePlugin plugin;

	@Inject
	StashOverlay(ShortestCluePlugin plugin)
	{
		super(plugin);
		this.plugin = plugin;
		setPosition(OverlayPosition.TOP_LEFT);
		addMenuEntry(RUNELITE_OVERLAY_CONFIG, OPTION_CONFIGURE, "Shortest Clue");
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!plugin.isStashUnknown())
		{
			return null;
		}

		panelComponent.getChildren().add(TitleComponent.builder()
			.text("Shortest Clue")
			.build());
		panelComponent.getChildren().add(LineComponent.builder()
			.left("Read Watson's noticeboard or your study's STASH chart, or search the unit.")
			.build());
		return super.render(graphics);
	}
}
