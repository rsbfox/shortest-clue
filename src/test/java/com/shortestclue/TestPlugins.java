package com.shortestclue;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.lang.reflect.Field;
import java.util.List;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.cluescrolls.ClueScrollPlugin;

/**
 * Gives a test's Shortest Clue the plugin manager RuneLite would inject, holding this Clue Scroll plugin, since
 * Shortest Clue looks the Clue Scroll plugin up there when it needs it.
 */
public final class TestPlugins
{
	private TestPlugins()
	{
	}

	public static <T extends ShortestCluePlugin> T withClues(T plugin, ClueScrollPlugin clues)
	{
		PluginManager pluginManager = mock(PluginManager.class);
		when(pluginManager.getPlugins()).thenReturn(List.<Plugin>of(clues));
		try
		{
			Field field = ShortestCluePlugin.class.getDeclaredField("pluginManager");
			field.setAccessible(true);
			field.set(plugin, pluginManager);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
		return plugin;
	}

	public static <T extends ShortestCluePlugin> T withClues(T plugin)
	{
		return withClues(plugin, new ClueScrollPlugin());
	}
}
