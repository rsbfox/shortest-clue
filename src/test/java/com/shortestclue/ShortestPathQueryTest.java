package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/** The Shortest Path messages only the local features send: questions about a route, which show no path. */
public class ShortestPathQueryTest
{
	private final EventBus eventBus = mock(EventBus.class);
	private final ShortestPathClient client = new ShortestPathClient(eventBus, mock(ConfigManager.class));

	private PluginMessage posted()
	{
		ArgumentCaptor<PluginMessage> captor = ArgumentCaptor.forClass(PluginMessage.class);
		verify(eventBus).post(captor.capture());
		return captor.getValue();
	}

	@Test
	public void queryCarriesItsIdStartTargetsAndItems()
	{
		WorldPoint start = new WorldPoint(3222, 3218, 0);
		WorldPoint target = new WorldPoint(3200, 3200, 0);
		List<Set<Integer>> items = List.of(Set.of(1, 2));
		client.query("q", start, Set.of(target), items);
		PluginMessage message = posted();
		assertEquals("shortestpath", message.getNamespace());
		assertEquals("query", message.getName());
		assertEquals(Map.of("id", "q", "start", start, "target", Set.of(Map.of("point", target, "requirements", items))),
			message.getData());
	}

	@Test
	public void onlyShortestPathResultsAreQueryResults()
	{
		assertTrue(ShortestPathClient.isQueryResult(new PluginMessage("shortestpath", "result")));
		assertFalse(ShortestPathClient.isQueryResult(new PluginMessage("shortestpath", "path")));
		assertFalse(ShortestPathClient.isQueryResult(new PluginMessage("other", "result")));
	}

	@Test
	public void theItemsShortestPathDoesNotFindAreReadFromItsAnswer()
	{
		assertEquals(Set.of(Set.of(952, 28045), Set.of(590)), ShortestPathClient.missingItems(new PluginMessage("shortestpath",
			"result", Map.of("missingItems", List.of(List.of(952, 28045), List.of(590))))));
		assertEquals(Set.of(), ShortestPathClient.missingItems(new PluginMessage("shortestpath", "result", Map.of("id", "q"))));
	}
}
