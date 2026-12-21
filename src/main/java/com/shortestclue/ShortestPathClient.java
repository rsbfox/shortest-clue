package com.shortestclue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;

/**
 * Sends path and clear requests to the Shortest Path plugin. This is the only
 * place that knows Shortest Path's plugin message names and config keys.
 */
@Singleton
class ShortestPathClient
{
	private static final String NAMESPACE = "shortestpath";

	private final EventBus eventBus;
	private final ConfigManager configManager;

	@Inject
	ShortestPathClient(EventBus eventBus, ConfigManager configManager)
	{
		this.eventBus = eventBus;
		this.configManager = configManager;
	}

	/**
	 * Paths to the closest of {@code targets}, arriving with one item from each
	 * group in {@code requiredItems} and visiting a bank when necessary.
	 *
	 * @param stayUp whether to keep the path up once it gets near a target, until another path or a clear
	 */
	void requestPath(WorldPoint start, Set<WorldPoint> targets, List<Set<Integer>> requiredItems,
		boolean wildernessRequired, boolean stayUp)
	{
		// Only the identified steps override avoidWilderness; every other path
		// sends back the user's current setting so a prior override doesn't leak.
		String avoidWildernessConfig = configManager.getConfiguration(NAMESPACE, "avoidWilderness");
		boolean avoidWilderness = avoidWildernessConfig == null || Boolean.parseBoolean(avoidWildernessConfig);

		Map<String, Object> data = new HashMap<>();
		data.put("start", start);
		// Plain points when no items are needed, for plugins that can't read the wrapped ones
		data.put("target", requiredItems.isEmpty() ? targets : targetMaps(targets, requiredItems));

		Map<String, Object> configOverride = new HashMap<>();
		configOverride.put("avoidWilderness", wildernessRequired ? Boolean.FALSE : avoidWilderness);
		if (stayUp)
		{
			configOverride.put("finishDistance", -1);
		}
		data.put("config", configOverride);
		eventBus.post(new PluginMessage(NAMESPACE, "path", data));
	}

	private static Set<Map<String, Object>> targetMaps(Set<WorldPoint> targets, List<Set<Integer>> requiredItems)
	{
		Set<Map<String, Object>> targetMaps = new HashSet<>();
		for (WorldPoint target : targets)
		{
			Map<String, Object> targetMap = new HashMap<>();
			targetMap.put("point", target);
			if (!requiredItems.isEmpty())
			{
				targetMap.put("requirements", requiredItems);
			}
			targetMaps.add(targetMap);
		}
		return targetMaps;
	}

	/**
	 * Asks for a route without showing it. The answer is a message with this id: see {@link #isQueryResult}.
	 */
	void query(String id, WorldPoint start, Set<WorldPoint> targets, List<Set<Integer>> requiredItems)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("id", id);
		data.put("start", start);
		data.put("target", targetMaps(targets, requiredItems));
		eventBus.post(new PluginMessage(NAMESPACE, "query", data));
	}

	static boolean isQueryResult(PluginMessage message)
	{
		return NAMESPACE.equals(message.getNamespace()) && "result".equals(message.getName());
	}

	/** The required item groups of a query that Shortest Path found neither carried nor in the bank. */
	@SuppressWarnings("unchecked")
	static Set<Set<Integer>> missingItems(PluginMessage result)
	{
		List<List<Integer>> missing = (List<List<Integer>>) result.getData().getOrDefault("missingItems", List.of());
		return missing.stream().map(Set::copyOf).collect(Collectors.toSet());
	}

	void clearPath()
	{
		eventBus.post(new PluginMessage(NAMESPACE, "clear", new HashMap<>()));
	}
}
