package com.alpsbte.dhaddon.feature;

import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The widened layouts, checked against DH's own (unmixed in tests) util classes. */
class ExtendedHeightTest {

	static final int[] YS = {0, 1, 2031, 4094, 4095, 4096, 4097, 6063, 8190};
	static final int[] IDS = {0, 1, 300, 0xFFFF, (int) ExtendedHeight.ID_MASK};

	@Test
	void fullRoundTripUpTo8191() throws Exception {
		for (int id : IDS) for (int bottom : YS) for (int height : YS) for (int light = 0; light < 16; light += 5) {
			if (height == 0 || bottom + height > ExtendedHeight.MAX_Y) continue;
			byte block = (byte) light, sky = (byte) (15 - light);
			long dp = ExtendedHeight.encodeFull(id, height, bottom, block, sky);
			assertNull(ExtendedHeight.fullDataProblem(id, height, bottom, block, sky));
			assertEquals(id, ExtendedHeight.fullId(dp));
			assertEquals(height, ExtendedHeight.fullHeight(dp));
			assertEquals(bottom, ExtendedHeight.fullBottomY(dp));
			// Light is DH's own layout, unchanged.
			assertEquals(light, FullDataPointUtil.getBlockLight(dp));
			assertEquals(15 - light, FullDataPointUtil.getSkyLight(dp));
		}
		assertEquals(1, ExtendedHeight.fullHeight(ExtendedHeight.encodeFull(0, 1, ExtendedHeight.MAX_Y - 1, (byte) 0, (byte) 0)));
	}

	/** The vector of protocol section 8, which the plugin's DataPointTest checks too. */
	@Test
	void fullLayoutMatchesTheProtocol() {
		assertEquals(5L | 1L << 29 | 1L << 30 | 10L << 32 | 20L << 44, ExtendedHeight.encodeFull(5, 4106, 4116, (byte) 0, (byte) 0));
	}

	@Test
	void fullDataPointsBelow4096KeepDhsBits() throws Exception {
		for (int id : IDS) for (int bottom : YS) for (int height : YS) {
			if (height == 0 || bottom + height > 4095) continue;
			long dh = FullDataPointUtil.encode(id, height, bottom, (byte) 7, (byte) 15);
			assertEquals(dh, ExtendedHeight.encodeFull(id, height, bottom, (byte) 7, (byte) 15));
			assertEquals(FullDataPointUtil.getId(dh), ExtendedHeight.fullId(dh));
			assertEquals(FullDataPointUtil.getHeight(dh), ExtendedHeight.fullHeight(dh));
			assertEquals(FullDataPointUtil.getBottomY(dh), ExtendedHeight.fullBottomY(dh));
			assertEquals(FullDataPointUtil.setHeight(dh, 17), ExtendedHeight.setFullHeight(dh, 17));
			assertEquals(FullDataPointUtil.setBottomY(dh, 3000), ExtendedHeight.setFullBottomY(dh, 3000));
			assertEquals(FullDataPointUtil.setId(dh, 42), ExtendedHeight.setFullId(dh, 42));
		}
	}

	@Test
	void fullSettersTouchOnlyTheirField() {
		long dp = ExtendedHeight.encodeFull(1234, 5000, 3000, (byte) 9, (byte) 4);
		long changed = ExtendedHeight.setFullId(ExtendedHeight.setFullBottomY(ExtendedHeight.setFullHeight(dp, 4097), 8000), 77);
		assertEquals(77, ExtendedHeight.fullId(changed));
		assertEquals(4097, ExtendedHeight.fullHeight(changed));
		assertEquals(8000, ExtendedHeight.fullBottomY(changed));
		assertEquals(9, FullDataPointUtil.getBlockLight(changed));
		assertEquals(4, FullDataPointUtil.getSkyLight(changed));
		assertEquals(dp, ExtendedHeight.setFullId(ExtendedHeight.setFullBottomY(ExtendedHeight.setFullHeight(changed, 5000), 3000), 1234));
	}

	@Test
	void fullValidationFollowsTheNewRange() {
		assertNull(ExtendedHeight.fullDataProblem(0, 8191, 0, (byte) 0, (byte) 15));
		assertNotNull(ExtendedHeight.fullDataProblem(0, 8192, 0, (byte) 0, (byte) 0));
		assertNotNull(ExtendedHeight.fullDataProblem(0, 100, 8100, (byte) 0, (byte) 0));
		assertNotNull(ExtendedHeight.fullDataProblem(1 << 29, 1, 0, (byte) 0, (byte) 0));
		assertNotNull(ExtendedHeight.fullDataProblem(-1, 1, 0, (byte) 0, (byte) 0));
		assertNotNull(ExtendedHeight.fullDataProblem(0, 0, 0, (byte) 0, (byte) 0));
		assertNotNull(ExtendedHeight.fullDataProblem(0, 1, 0, (byte) 16, (byte) 0));
	}

	@Test
	void renderRoundTripUpTo8191() {
		for (int min : YS) for (int max : YS) {
			if (min > max) continue;
			for (int material = 0; material < 16; material += 5) for (int light = 0; light < 16; light += 5) {
				long dp = ExtendedHeight.createRender(200, 0x12, 0xAB, 0xFF, max, min, light, 15 - light, material);
				assertNull(ExtendedHeight.renderDataProblem(200, 0x12, 0xAB, 0xFF, max, min, light, 15 - light, material));
				assertEquals(min, ExtendedHeight.renderMinY(dp));
				assertEquals(max, ExtendedHeight.renderMaxY(dp));
				// Every other field is DH's own layout; red and blue lose only their lowest bit.
				assertEquals(RenderDataPointUtil.getAlpha(RenderDataPointUtil.createDataPoint(200, 0, 0, 0, 1, 0, 0, 0, 0)), RenderDataPointUtil.getAlpha(dp));
				assertEquals(0x12, RenderDataPointUtil.getRed(dp) & 0xFE);
				assertEquals(0xAB, RenderDataPointUtil.getGreen(dp));
				assertEquals(0xFE, RenderDataPointUtil.getBlue(dp) & 0xFE);
				assertEquals(light, RenderDataPointUtil.getLightSky(dp));
				assertEquals(15 - light, RenderDataPointUtil.getLightBlock(dp));
				assertEquals(material, RenderDataPointUtil.getBlockMaterialId(dp));
				assertEquals(min == 0 && max == 0, ExtendedHeight.renderZeroHeight(dp));
			}
		}
		assertEquals(ExtendedHeight.MAX_Y, ExtendedHeight.renderMaxY(ExtendedHeight.createRender(255, 0, 0, 0, ExtendedHeight.MAX_Y, 0, 0, 0, 0)));
	}

	/** Below 4096 the only difference to DH is the lowest bit of red and blue, so alpha keeps all 16 levels. */
	@Test
	void renderDataPointsBelow4096AreDhsBitsButTwoColourBits() {
		long colourLowBits = 1L << 32 | 1L << 48;
		for (int alpha = 0; alpha < 256; alpha++) for (int colour : new int[] {0, 1, 0x7F, 0x80, 0xFF}) {
			long dh = RenderDataPointUtil.createDataPoint(alpha, colour, colour, colour, 4000, 64, 15, 3, 9);
			long extended = ExtendedHeight.createRender(alpha, colour, colour, colour, 4000, 64, 15, 3, 9);
			assertEquals(dh & ~colourLowBits, extended);
			assertEquals(RenderDataPointUtil.getAlpha(dh), RenderDataPointUtil.getAlpha(extended), "alpha " + alpha);
			assertEquals(RenderDataPointUtil.getYMax(dh), ExtendedHeight.renderMaxY(extended));
			assertEquals(RenderDataPointUtil.getYMin(dh), ExtendedHeight.renderMinY(extended));
		}
	}

	@Test
	void renderSettersTouchOnlyTheirField() {
		long dp = ExtendedHeight.createRender(255, 10, 20, 30, 6000, 4200, 15, 2, 5);
		long changed = ExtendedHeight.setRenderColour(ExtendedHeight.setRenderColour(
				ExtendedHeight.setRenderMaxY(ExtendedHeight.setRenderMinY(dp, 100), 8191), ExtendedHeight.RENDER_MAX_Y_HIGH_BIT, 0xFF), ExtendedHeight.RENDER_MIN_Y_HIGH_BIT, 0x00);
		assertEquals(100, ExtendedHeight.renderMinY(changed));
		assertEquals(8191, ExtendedHeight.renderMaxY(changed));
		assertEquals(0xFF, RenderDataPointUtil.getRed(changed)); // 0xFE from the colour, 1 from max Y bit 12
		assertEquals(0x00, RenderDataPointUtil.getBlue(changed));
		assertEquals(dp, ExtendedHeight.setRenderColour(ExtendedHeight.setRenderColour(
				ExtendedHeight.setRenderMaxY(ExtendedHeight.setRenderMinY(changed, 4200), 6000), ExtendedHeight.RENDER_MAX_Y_HIGH_BIT, 10), ExtendedHeight.RENDER_MIN_Y_HIGH_BIT, 30));
		// The colour setters keep the Y bits.
		long high = ExtendedHeight.createRender(255, 0, 0, 0, 8191, 4096, 0, 0, 0);
		long recoloured = ExtendedHeight.setRenderColour(ExtendedHeight.setRenderColour(high, ExtendedHeight.RENDER_MAX_Y_HIGH_BIT, 0), ExtendedHeight.RENDER_MIN_Y_HIGH_BIT, 0);
		assertEquals(8191, ExtendedHeight.renderMaxY(recoloured));
		assertEquals(4096, ExtendedHeight.renderMinY(recoloured));
		// 4096 has no low bits: the 13th bit alone must keep it non-void.
		assertFalse(ExtendedHeight.renderZeroHeight(ExtendedHeight.setRenderMaxY(ExtendedHeight.setRenderMinY(0, 4096), 4096)));
	}
}
