package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.ExtendedHeight;
import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import com.seibel.distanthorizons.core.util.objects.DataCorruptedException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/**
 * Extended height: 13-bit height and bottom Y in the full data point ({@link ExtendedHeight}). DH's other
 * methods ({@code validateDatapoint}, {@code remap}, {@code toString}, light) only go through these.
 */
@Mixin(FullDataPointUtil.class)
public abstract class FullDataPointUtilMixin {

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long encode(int id, int height, int bottomY, byte blockLight, byte skyLight) throws DataCorruptedException {
		if (FullDataPointUtil.RUN_VALIDATION) {
			validateData(id, height, bottomY, blockLight, skyLight);
		}
		return ExtendedHeight.encodeFull(id, height, bottomY, blockLight, skyLight);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static void validateData(int id, int height, int bottomY, byte blockLight, byte skyLight) throws DataCorruptedException {
		String problem = ExtendedHeight.fullDataProblem(id, height, bottomY, blockLight, skyLight);
		if (problem != null) {
			throw new DataCorruptedException(problem);
		}
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static int getId(long dataPoint) {
		return ExtendedHeight.fullId(dataPoint);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static int getHeight(long dataPoint) {
		return ExtendedHeight.fullHeight(dataPoint);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static int getBottomY(long dataPoint) {
		return ExtendedHeight.fullBottomY(dataPoint);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long setId(long dataPoint, int id) {
		return ExtendedHeight.setFullId(dataPoint, id);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long setHeight(long dataPoint, int height) {
		return ExtendedHeight.setFullHeight(dataPoint, height);
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long setBottomY(long dataPoint, int bottomY) {
		return ExtendedHeight.setFullBottomY(dataPoint, bottomY);
	}
}
