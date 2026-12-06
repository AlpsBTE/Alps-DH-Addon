package com.alpsbte.dhaddon.session;

import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.alpsbte.dhaddon.Fixtures.ALPS;
import static com.alpsbte.dhaddon.Fixtures.TERRA1;
import static com.alpsbte.dhaddon.Fixtures.TERRA2;
import static com.alpsbte.dhaddon.Fixtures.alps;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Level matching of protocol section 5.2: dimension and server level key must both match. */
class StackSessionTest {

	static final ChannelMessage.Stack OTHER = new ChannelMessage.Stack("other", 0, 0, 100, 0, 0,
			List.of(new ChannelMessage.Layer("minecraft:moon", "moon", 0)), ChannelProtocol.WINDOW_HEIGHT);

	static final ChannelMessage.StackInfo INFO = new ChannelMessage.StackInfo(List.of(OTHER, ALPS));

	@Test
	void matchesDimensionAndKey() {
		assertEquals(new StackSession.Match(ALPS, TERRA1), StackSession.findLayer(INFO, "minecraft:terra1", "Terra1"));
		assertEquals(new StackSession.Match(ALPS, TERRA2), StackSession.findLayer(INFO, "minecraft:terra2", "dhs-stack:alps-b0"));
	}

	@Test
	void bothMustMatch() {
		// Late hello: DH still has the level under the world's own key, the layer announces the stack key.
		assertNull(StackSession.findLayer(INFO, "minecraft:terra2", "Terra2"));
		assertNull(StackSession.findLayer(INFO, "minecraft:terra2", "Terra1"));
		assertNull(StackSession.findLayer(INFO, "minecraft:overworld", "Terra1"));
	}

	@Test
	void nothingWithoutStackInfoOrKey() {
		assertNull(StackSession.findLayer(null, "minecraft:terra1", "Terra1"));
		assertNull(StackSession.findLayer(INFO, "minecraft:terra1", null));
		assertNull(StackSession.findLayer(new ChannelMessage.StackInfo(List.of()), "minecraft:terra1", "Terra1"));
	}

	@Test
	void windowBaseIsInTheLevelsOwnY() {
		// Protocol 5.2: Terra2 with base 0 is level Y -4032, Terra1 stays at 0.
		assertEquals(-4032, new StackSession.ActiveLayer(null, ALPS, TERRA2).windowBaseInLevel());
		assertEquals(0, new StackSession.ActiveLayer(null, ALPS, TERRA1).windowBaseInLevel());
		assertEquals(-3532, new StackSession.ActiveLayer(null, alps(0, -64, 6063, 500, 0), TERRA2).windowBaseInLevel());
		// Clamped, not wrapped.
		assertEquals(Integer.MIN_VALUE, new StackSession.ActiveLayer(null, alps(0, 0, 0, Integer.MIN_VALUE, 0), TERRA2).windowBaseInLevel());
	}
}
