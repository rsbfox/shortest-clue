package com.shortestclue;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class ShortestPathClientTest
{
	private static final WorldPoint START = new WorldPoint(3222, 3218, 0);
	private static final Set<WorldPoint> TARGETS = Set.of(new WorldPoint(3200, 3200, 0));

	private EventBus eventBus;
	private ConfigManager configManager;
	private ShortestPathClient client;

	@Before
	public void setUp()
	{
		eventBus = mock(EventBus.class);
		configManager = mock(ConfigManager.class);
		client = new ShortestPathClient(eventBus, configManager);
	}

	private PluginMessage posted()
	{
		ArgumentCaptor<PluginMessage> captor = ArgumentCaptor.forClass(PluginMessage.class);
		verify(eventBus).post(captor.capture());
		return captor.getValue();
	}

	@SuppressWarnings("unchecked")
	private Object avoidWildernessSent()
	{
		return ((Map<String, Object>) posted().getData().get("config")).get("avoidWilderness");
	}

	@Test
	public void pathRequestCarriesStartAndTargets()
	{
		client.requestPath(START, TARGETS, List.of(), false, false);
		PluginMessage message = posted();
		assertEquals("shortestpath", message.getNamespace());
		assertEquals("path", message.getName());
		assertEquals(START, message.getData().get("start"));
		assertEquals(TARGETS, message.getData().get("target"));
	}

	@Test
	public void requiredItemsAreAttachedToEveryTarget()
	{
		WorldPoint other = new WorldPoint(3100, 3100, 0);
		List<Set<Integer>> spade = List.of(Set.of(952));
		client.requestPath(START, Set.of(TARGETS.iterator().next(), other), spade, false, false);
		assertEquals(Set.of(
				Map.of("point", TARGETS.iterator().next(), "requirements", spade),
				Map.of("point", other, "requirements", spade)),
			posted().getData().get("target"));
	}

	@Test
	public void avoidWildernessDefaultsToOnWhenUnset()
	{
		client.requestPath(START, TARGETS, List.of(), false, false);
		assertEquals(true, avoidWildernessSent());
	}

	@Test
	public void avoidWildernessFollowsUserSetting()
	{
		when(configManager.getConfiguration("shortestpath", "avoidWilderness")).thenReturn("false");
		client.requestPath(START, TARGETS, List.of(), false, false);
		assertEquals(false, avoidWildernessSent());
	}

	@Test
	public void wildernessOnlyTargetsOverrideUserSetting()
	{
		when(configManager.getConfiguration("shortestpath", "avoidWilderness")).thenReturn("true");
		client.requestPath(START, TARGETS, List.of(), true, false);
		assertEquals(false, avoidWildernessSent());
	}

	@Test
	public void aPathCanStayUpNearItsTarget()
	{
		client.requestPath(START, TARGETS, List.of(), false, false);
		assertEquals("the player's own setting", Map.of("avoidWilderness", true), posted().getData().get("config"));
		clearInvocations(eventBus);
		client.requestPath(START, TARGETS, List.of(), false, true);
		assertEquals(Map.of("avoidWilderness", true, "finishDistance", -1), posted().getData().get("config"));
	}

	@Test
	public void clearSendsClearMessage()
	{
		client.clearPath();
		PluginMessage message = posted();
		assertEquals("shortestpath", message.getNamespace());
		assertEquals("clear", message.getName());
	}
}
