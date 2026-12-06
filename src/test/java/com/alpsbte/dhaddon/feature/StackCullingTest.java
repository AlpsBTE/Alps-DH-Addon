package com.alpsbte.dhaddon.feature;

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

/** The culling box of protocol 5.2: the stack extent in the level's own Y, joined with DH's box. */
class StackCullingTest {

	static final int WINDOW = ChannelProtocol.Feature.STACK_WINDOW.mask();
	static final int CULLING = ChannelProtocol.Feature.CULLING.mask();

	static StackCulling.YRange range(int min, int max) {
		return new StackCulling.YRange(min, max);
	}

	@Test
	void eachLayerSeesTheWholeStack() {
		// DH's own box in Terra1 is Y -64..2032.
		assertEquals(range(-64, 6064), StackCulling.extentInLevel(ALPS, TERRA1, -64, 2032));
		// Terra2 is Y -2032..2031, offset 4032: stack -64 is Terra2 Y -4096.
		assertEquals(range(-4096, 2032), StackCulling.extentInLevel(ALPS, TERRA2, -2032, 2032));
	}

	@Test
	void neverSmallerThanDhsBox() {
		assertEquals(range(-64, 2032), StackCulling.extentInLevel(alps(0, 0, 100, 0, 0), TERRA1, -64, 2032));
	}

	@Test
	void invalidExtentIsIgnored() {
		assertNull(StackCulling.extentInLevel(alps(0, 100, 0, 0, 0), TERRA1, -64, 2032));
	}

	@Test
	void windowFromBothLayers() {
		// Base 0: stack Y 0..4094. In Terra1 that is Y 0..4094, in Terra2 Y -4032..62. The extent
		// (-64..6063) covers the whole window, so it doesn't clip.
		ChannelMessage.Stack stack = alps(WINDOW);
		assertEquals(range(0, 4095), StackCulling.windowInLevel(stack, TERRA1));
		assertEquals(range(-4032, 63), StackCulling.windowInLevel(stack, TERRA2));
	}

	@Test
	void extendedHeightReachesTheSummit() {
		int extended = WINDOW | ChannelProtocol.Feature.EXTENDED_HEIGHT.mask();
		// Window base -64, 8191 blocks: stack Y -64..8126, clipped to the extent's top 6063.
		ChannelMessage.Stack stack = new ChannelMessage.Stack("alps", extended, -64, 6063, -64, 0, List.of(TERRA1, TERRA2), 8191);
		assertEquals(range(-64, 6064), StackCulling.windowInLevel(stack, TERRA1));
		assertEquals(range(-4096, 2032), StackCulling.windowInLevel(stack, TERRA2));

		// The same height without EXTENDED_HEIGHT is ignored: 4095 blocks.
		ChannelMessage.Stack notExtended = new ChannelMessage.Stack("alps", WINDOW, -64, 6063, -64, 0, List.of(TERRA1, TERRA2), 8191);
		assertEquals(range(-64, 4031), StackCulling.windowInLevel(notExtended, TERRA1));
	}

	@Test
	void windowIsClippedToTheExtent() {
		assertEquals(range(0, 101), StackCulling.windowInLevel(alps(WINDOW, 0, 100, 0, 0), TERRA1));
		// An extent entirely above the window leaves nothing to draw: the whole window, still from the server.
		assertEquals(range(0, 4095), StackCulling.windowInLevel(alps(WINDOW, 5000, 6000, 0, 0), TERRA1));
		// Without a usable extent, the whole window.
		assertEquals(range(0, 4095), StackCulling.windowInLevel(alps(WINDOW, 100, 0, 0, 0), TERRA1));
	}

	@Test
	void stackWindowDecidesTheBoxEvenWithoutCulling() {
		// DH's box in Terra1 with the base overridden: Y 0..2064, half the window.
		assertEquals(range(0, 4095), StackCulling.serverRange(alps(WINDOW), TERRA1, 0, 2064));
		assertEquals(range(0, 4095), StackCulling.serverRange(alps(WINDOW | CULLING), TERRA1, 0, 2064));
		assertEquals(range(-64, 6064), StackCulling.serverRange(alps(CULLING), TERRA1, -64, 2032));
		assertNull(StackCulling.serverRange(alps(0), TERRA1, -64, 2032));
	}

	@Test
	void extremeValuesDoNotOverflow() {
		ChannelMessage.Stack huge = new ChannelMessage.Stack("huge", 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 0, 0, List.of(TERRA1), ChannelProtocol.WINDOW_HEIGHT);
		// The bottom goes below the int range, and the top's +1 above it.
		ChannelMessage.Layer up = new ChannelMessage.Layer("minecraft:x", "x", 10);
		assertEquals(range(Integer.MIN_VALUE, Integer.MAX_VALUE - 9), StackCulling.extentInLevel(huge, up, -64, 320));
		ChannelMessage.Layer down = new ChannelMessage.Layer("minecraft:y", "y", -10);
		assertEquals(range(Integer.MIN_VALUE + 10, Integer.MAX_VALUE), StackCulling.extentInLevel(huge, down, -64, 320));
	}
}
