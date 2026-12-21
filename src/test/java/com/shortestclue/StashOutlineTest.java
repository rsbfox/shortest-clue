package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.cluescrolls.clues.emote.STASHUnit;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import org.junit.Test;

public class StashOutlineTest
{
	private static final STASHUnit UNIT = STASHUnit.FINE_CLOTHES_ENTRANCE;
	private static final WorldPoint AT = UNIT.getWorldPoints()[0];
	/** The unit's place in the scene. */
	private static final int X = 40, Y = 50;

	private final Client client = mock(Client.class);
	private final WorldView view = mock(WorldView.class);
	private final ModelOutlineRenderer renderer = mock(ModelOutlineRenderer.class);
	private final StashOutline outline = new StashOutline(client, renderer, mock(ShortestClueConfig.class));

	@Test
	public void theUnitOnItsTileIsOutlinedAndNothingElse()
	{
		GameObject bush = mock(GameObject.class);
		GameObject unit = mock(GameObject.class);
		when(unit.getId()).thenReturn(UNIT.getObjectId());
		inScene(bush, unit, null);
		outline.render(null);
		verify(renderer, never()).drawOutline(any(GameObject.class), anyInt(), any(), anyInt());

		outline.show(UNIT, "Take out");
		outline.render(null);
		verify(renderer).drawOutline(eq(unit), anyInt(), any(), anyInt());
		verify(renderer, never()).drawOutline(eq(bush), anyInt(), any(), anyInt());
	}

	@Test
	public void aUnitOutOfSightIsNotOutlined()
	{
		inScene();
		when(view.getBaseX()).thenReturn(AT.getX() + 1000);
		outline.show(UNIT, "Take out");
		outline.render(null);
		verify(renderer, never()).drawOutline(any(GameObject.class), anyInt(), any(), anyInt());
	}

	@Test
	public void onlyTheSwampCavesUnitByTheCluesSpotCounts()
	{
		WorldPoint spot = PathLifecycleTest.emoteClue(STASHUnit.LUMBRIDGE_SWAMP_CAVES).getLocation(null);
		WorldPoint nearest = Arrays.stream(STASHUnit.LUMBRIDGE_SWAMP_CAVES.getWorldPoints())
			.min(Comparator.comparingInt(spot::distanceTo)).orElseThrow();
		assertEquals(Set.of(nearest), StashUnits.tiles(STASHUnit.LUMBRIDGE_SWAMP_CAVES));
	}

	private void inScene(GameObject... objects)
	{
		Tile tile = mock(Tile.class);
		when(tile.getGameObjects()).thenReturn(objects);
		Tile[][][] tiles = new Tile[4][104][104];
		tiles[AT.getPlane()][X][Y] = tile;
		Scene scene = mock(Scene.class);
		when(scene.getTiles()).thenReturn(tiles);
		when(client.getTopLevelWorldView()).thenReturn(view);
		when(view.getScene()).thenReturn(scene);
		when(view.getPlane()).thenReturn(AT.getPlane());
		when(view.getBaseX()).thenReturn(AT.getX() - X);
		when(view.getBaseY()).thenReturn(AT.getY() - Y);
		when(view.getSizeX()).thenReturn(104);
		when(view.getSizeY()).thenReturn(104);
	}
}
