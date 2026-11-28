package com.alpsbte.dhaddon.feature;

import com.alpsbte.dhaddon.Fixtures;
import com.alpsbte.dhaddon.session.StackSession;
import org.junit.jupiter.api.Test;

import static com.alpsbte.dhaddon.net.ChannelProtocol.Feature.CULLING;
import static com.alpsbte.dhaddon.net.ChannelProtocol.Feature.NEAR_LODS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Which overdraw value the addon sets: the server's, else DH's own. */
class NearLodsTest {

	static StackSession.ActiveLayer layer(int features, float nearLods) {
		return new StackSession.ActiveLayer(null, Fixtures.alps(features, -64, 6063, 0, nearLods), Fixtures.TERRA1);
	}

	@Test
	void serverValueInAStackWithTheFeature() {
		assertEquals(0.25f, NearLods.target(layer(NEAR_LODS.mask(), 0.25f)));
		assertEquals(0.05f, NearLods.target(layer(NEAR_LODS.mask(), 0.05f)));
		assertEquals(1.0f, NearLods.target(layer(NEAR_LODS.mask(), 1.0f)));
	}

	@Test
	void offUnlessTheServerSentAValidValue() {
		assertNull(NearLods.target(null));
		// The value is only meaningful with the bit (protocol section 4).
		assertNull(NearLods.target(layer(CULLING.mask(), 0.25f)));
		// Outside DH's range: ignored, not clamped.
		for (float invalid : new float[] {0f, 0.01f, 1.5f, Float.NaN}) {
			assertNull(NearLods.target(layer(NEAR_LODS.mask(), invalid)), String.valueOf(invalid));
		}
	}
}
