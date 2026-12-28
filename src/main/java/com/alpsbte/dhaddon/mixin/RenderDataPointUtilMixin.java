package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.ExtendedHeight;
import com.seibel.distanthorizons.core.util.LodUtil;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/**
 * Extended height: 13-bit min and max Y in the render data point, the 13th bits in the lowest bit of
 * blue and red ({@link ExtendedHeight}). The 6-argument {@code createDataPoint} and {@code toString} only
 * go through these; {@code getColor} and the colour getters read those bits as a colour change of 1/255;
 * {@code compareDatapointPriority} is gone in DH 3.4.0.
 */
@Mixin(RenderDataPointUtil.class)
public abstract class RenderDataPointUtilMixin {

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long createDataPoint(int alpha, int red, int green, int blue, int maxY, int minY, int skyLight, int blockLight, int material) {
		if (RenderDataPointUtil.RUN_VALIDATION) {
			String problem = ExtendedHeight.renderDataProblem(alpha, red, green, blue, maxY, minY, skyLight, blockLight, material);
			if (problem != null) {
				LodUtil.assertNotReach(problem);
			}
		}
		return ExtendedHeight.createRender(alpha, red, green, blue, maxY, minY, skyLight, blockLight, material);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static short getYMax(long dataPoint) {
		return (short) ExtendedHeight.renderMaxY(dataPoint);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static short getYMin(long dataPoint) {
		return (short) ExtendedHeight.renderMinY(dataPoint);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long setYMin(long dataPoint, int minY) {
		return ExtendedHeight.setRenderMinY(dataPoint, minY);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static boolean hasZeroHeight(long dataPoint) {
		return ExtendedHeight.renderZeroHeight(dataPoint);
	}
}
