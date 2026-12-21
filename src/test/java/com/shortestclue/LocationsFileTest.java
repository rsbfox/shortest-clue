package com.shortestclue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeMap;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

/**
 * Writes every tile Shortest Clue sends in place of, or as well as, RuneLite's to {@code build/locations.tsv}.
 * CI checks them with osrs-pathfinding/check-locations, against Shortest Path's map.
 *
 * <p>Also writes RuneLite's own clue tiles, apart from those we correct, to {@code build/runelite-locations.tsv}.
 * CI checks those too but doesn't fail on them: an unreachable one is a lead for a new correction.
 */
public class LocationsFileTest
{
	@Test
	public void writeLocations() throws IOException
	{
		// Keyed by the line's tile text, so a tile listed for two reasons is written once
		Map<String, String> lines = new TreeMap<>();
		ClueDestinations.REMAPPED_DESTINATIONS.forEach((from, to) -> lines.put(tile(to), "remap of " + tile(from)));
		ClueDestinations.WILDERNESS_REQUIRED_TARGETS.forEach(t -> lines.putIfAbsent(tile(t), "wilderness-only target"));
		lines.put(tile(ClueDestinations.FALO_THE_BARD_LOCATION), "Falo the Bard");
		lines.put(tile(ClueDestinations.SHERLOCK_LOCATION), "Sherlock");
		lines.put(tile(ClueDestinations.CHARLIE_THE_TRAMP_LOCATION), "Charlie the Tramp");
		KillSteps.STEPS.forEach((text, step) ->
			step.places.forEach(t -> lines.putIfAbsent(tile(t), "kill step: " + text)));
		KillSteps.GET_BONES.places.forEach(t -> lines.putIfAbsent(tile(t), "barbarian that drops mangled bones"));
		KillSteps.BURN_BONES.places.forEach(t -> lines.putIfAbsent(tile(t), "pyre site of the barbarian spirit"));
		KeySteps.STEPS.forEach((text, step) ->
			step.npcLocations.forEach(t -> lines.putIfAbsent(tile(t), "key step: " + text)));

		write("locations.tsv", "Tiles Shortest Clue sends to Shortest Path", lines);
	}

	@Test
	public void writeRuneLiteLocations() throws IOException
	{
		Map<String, String> lines = new TreeMap<>();
		RuneLiteClueLocations.labelled().forEach((point, label) ->
		{
			if (!ClueDestinations.REMAPPED_DESTINATIONS.containsKey(point))
			{
				lines.put(tile(point), label);
			}
		});
		write("runelite-locations.tsv", "RuneLite's clue tiles that Shortest Clue doesn't correct", lines);
	}

	private static void write(String name, String description, Map<String, String> lines) throws IOException
	{
		StringBuilder file = new StringBuilder("# " + description + ". Written by LocationsFileTest.\n");
		lines.forEach((tile, label) -> file.append(tile).append('\t').append(label).append('\n'));
		Path path = Paths.get("build", name);
		Files.createDirectories(path.getParent());
		Files.writeString(path, file);
	}

	private static String tile(WorldPoint point)
	{
		return point.getX() + " " + point.getY() + " " + point.getPlane();
	}
}
