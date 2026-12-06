package com.alpsbte.dhaddon.feature;

/**
 * Extended height: DH's two data point layouts with
 * 13-bit Y and height (0 … 8191) instead of 12. The mixins on {@code FullDataPointUtil},
 * {@code RenderDataPointUtil} and {@code RenderDataPointReducingList} delegate here.
 *
 * <p>Full data point (stored and sent): the 13th bits take the unused top of the ID field, every
 * other field stays where it is, so a data point with ID below 2^29 and Y below 4096 has the same
 * bits as in DH's own layout:
 * <pre>
 * bits  0–28  ID          bit 29  height bit 12    bit 30  bottom Y bit 12
 * bits 32–43  height 0–11 bits 44–55  bottom Y 0–11 bits 56–59 sky light  bits 60–63 block light
 * </pre>
 *
 * <p>Render data point (memory only): the 13th Y bits take the lowest bit of blue and of red, a
 * colour change of 1/255 nobody can see. Every field stays where it is, alpha keeps its 16 levels:
 * <pre>
 * bits 0–3 sky light  4–7 block light  8–19 min Y 0–11  20–31 max Y 0–11
 * bit 32 min Y bit 12  33–39 blue 1–7  40–47 green  48 max Y bit 12  49–55 red 1–7
 * bits 56–59 alpha (DH's)  bits 60–63 Iris material
 * </pre>
 */
public final class ExtendedHeight {

	/**
	 * Are the overwrites applied? On unless {@code -Dalpsdhaddon.extendedHeight=false}: then DH keeps its own
	 * layout and {@code EXTENDED_HEIGHT} is not offered, so extended-height stacks fall back to per-world LODs.
	 */
	public static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("alpsdhaddon.extendedHeight"));

	/** Highest storable Y, and the highest exclusive top of a data point. */
	public static final int MAX_Y = 8191;

	static final long ID_MASK = 0x1FFFFFFFL;

	/** Render data point bits that carry the 13th bit of min Y (blue's lowest) and max Y (red's lowest). */
	public static final int RENDER_MIN_Y_HIGH_BIT = 32;
	public static final int RENDER_MAX_Y_HIGH_BIT = 48;

	private ExtendedHeight() {}

	// Full data point

	public static long encodeFull(int id, int height, int bottomY, byte blockLight, byte skyLight) {
		return setFullBottomY(setFullHeight(id & ID_MASK, height), bottomY) | (long) blockLight << 60 | (long) skyLight << 56;
	}

	public static int fullId(long dataPoint) {
		return (int) (dataPoint & ID_MASK);
	}

	public static int fullHeight(long dataPoint) {
		return (int) (dataPoint >>> 32 & 0xFFF | (dataPoint >>> 29 & 1) << 12);
	}

	public static int fullBottomY(long dataPoint) {
		return (int) (dataPoint >>> 44 & 0xFFF | (dataPoint >>> 30 & 1) << 12);
	}

	public static long setFullId(long dataPoint, int id) {
		return dataPoint & ~ID_MASK | id & ID_MASK;
	}

	public static long setFullHeight(long dataPoint, int height) {
		return dataPoint & ~(0xFFFL << 32 | 1L << 29) | (height & 0xFFFL) << 32 | (height >>> 12 & 1L) << 29;
	}

	public static long setFullBottomY(long dataPoint, int bottomY) {
		return dataPoint & ~(0xFFFL << 44 | 1L << 30) | (bottomY & 0xFFFL) << 44 | (bottomY >>> 12 & 1L) << 30;
	}

	/** DH's {@code FullDataPointUtil.validateData} with the wider ranges; null if valid. */
	public static String fullDataProblem(int id, int height, int bottomY, byte blockLight, byte skyLight) {
		if (id < 0 || id > ID_MASK) {
			return "Full datapoint ID [" + id + "] must be in the range [0 - " + ID_MASK + "].";
		}
		if (bottomY < 0 || bottomY >= MAX_Y) {
			return "Full datapoint relative min y [" + bottomY + "] must be in the range [0 - " + (MAX_Y - 1) + "] (inclusive).";
		}
		if (height <= 0 || height > MAX_Y) {
			return "Full datapoint height [" + height + "] must be in the range [1 - " + MAX_Y + "] (inclusive).";
		}
		if (bottomY + height > MAX_Y) {
			return "Full datapoint y+depth [" + (bottomY + height) + "] is higher than the maximum world Y height [" + MAX_Y + "].";
		}
		if (blockLight < 0 || blockLight > 15) {
			return "Full datapoint block light [" + blockLight + "] must be in the range [0 - 15] (inclusive).";
		}
		if (skyLight < 0 || skyLight > 15) {
			return "Full datapoint sky light [" + skyLight + "] must be in the range [0 - 15] (inclusive).";
		}
		return null;
	}

	// Render data point

	public static long createRender(int alpha, int red, int green, int blue, int maxY, int minY, int skyLight, int blockLight, int material) {
		// DH's own layout (it keeps alpha's top 4 bits); the Y setters then take the two colour bits.
		long dataPoint = (alpha >>> 4 & 15L) << 56
				| (red & 255L) << 48 | (green & 255L) << 40 | (blue & 255L) << 32
				| (blockLight & 15L) << 4 | (skyLight & 15L)
				| (material & 15L) << 60;
		return setRenderMinY(setRenderMaxY(dataPoint, maxY), minY);
	}

	public static int renderMinY(long dataPoint) {
		return (int) (dataPoint >>> 8 & 0xFFF | (dataPoint >>> RENDER_MIN_Y_HIGH_BIT & 1) << 12);
	}

	public static int renderMaxY(long dataPoint) {
		return (int) (dataPoint >>> 20 & 0xFFF | (dataPoint >>> RENDER_MAX_Y_HIGH_BIT & 1) << 12);
	}

	public static long setRenderMinY(long dataPoint, int minY) {
		return dataPoint & ~(0xFFFL << 8 | 1L << RENDER_MIN_Y_HIGH_BIT) | (minY & 0xFFFL) << 8 | (minY >>> 12 & 1L) << RENDER_MIN_Y_HIGH_BIT;
	}

	public static long setRenderMaxY(long dataPoint, int maxY) {
		return dataPoint & ~(0xFFFL << 20 | 1L << RENDER_MAX_Y_HIGH_BIT) | (maxY & 0xFFFL) << 20 | (maxY >>> 12 & 1L) << RENDER_MAX_Y_HIGH_BIT;
	}

	/** Red (shift 48) or blue (shift 32) without touching the Y bit in its lowest bit. */
	public static long setRenderColour(long dataPoint, int shift, int value) {
		return dataPoint & ~(0xFEL << shift) | (value & 0xFEL) << shift;
	}

	/** Min and max Y both 0: DH's "void" data point. */
	public static boolean renderZeroHeight(long dataPoint) {
		return (dataPoint & (0xFFFFFFL << 8 | 1L << RENDER_MIN_Y_HIGH_BIT | 1L << RENDER_MAX_Y_HIGH_BIT)) == 0;
	}

	/** The checks of DH's {@code RenderDataPointUtil.createDataPoint} with the wider Y range; null if valid. */
	public static String renderDataProblem(int alpha, int red, int green, int blue, int maxY, int minY, int skyLight, int blockLight, int material) {
		if (maxY < 0 || maxY > MAX_Y || minY < 0 || minY > maxY) {
			return "Trying to create datapoint with min Y [" + minY + "] and max Y [" + maxY + "] out of range!";
		}
		if ((skyLight | blockLight) >>> 4 != 0 || (alpha | red | green | blue | material) >>> 8 != 0) {
			return "Trying to create datapoint with argb [" + alpha + "," + red + "," + green + "," + blue + "], light [" + skyLight + "," + blockLight
					+ "] or material [" + material + "] out of range!";
		}
		return null;
	}
}
