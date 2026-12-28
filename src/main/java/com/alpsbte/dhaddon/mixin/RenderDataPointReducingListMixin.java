package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.ExtendedHeight;
import com.seibel.distanthorizons.core.dataObjects.render.columnViews.ColumnRenderView;
import com.seibel.distanthorizons.core.util.RenderDataPointReducingList;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.function.LongPredicate;

/**
 * Extended height: the methods of this class that take render data points apart with their own masks
 * instead of {@link RenderDataPointUtil} ({@link ExtendedHeight}). {@code setMaxY}, {@code setRed} and
 * {@code setBlue} have no callers in DH 3.4.0 and are overwritten so a later caller can't wrap Y.
 */
@Mixin(RenderDataPointReducingList.class)
public abstract class RenderDataPointReducingListMixin {

	@Shadow
	public abstract long getData(int index);

	@Shadow
	public abstract void setData(int index, long dataPoint);

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public void setMinY(int index, int minY) {
		this.setData(index, ExtendedHeight.setRenderMinY(this.getData(index), minY));
	}

	/**
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public void setMaxY(int index, int maxY) {
		this.setData(index, ExtendedHeight.setRenderMaxY(this.getData(index), maxY));
	}

	/**
	 * @author Alps BTE
	 * @reason red's lowest bit is max Y bit 12
	 */
	@Overwrite
	public void setRed(int index, int red) {
		this.setData(index, ExtendedHeight.setRenderColour(this.getData(index), ExtendedHeight.RENDER_MAX_Y_HIGH_BIT, red));
	}

	/**
	 * @author Alps BTE
	 * @reason blue's lowest bit is min Y bit 12
	 */
	@Overwrite
	public void setBlue(int index, int blue) {
		this.setData(index, ExtendedHeight.setRenderColour(this.getData(index), ExtendedHeight.RENDER_MIN_Y_HIGH_BIT, blue));
	}

	/**
	 * DH's version, with the bottom Y set through {@link ExtendedHeight}: the highest visible data point,
	 * stretched down to the lowest visible bottom. Points {@code skip} accepts don't count (DH 3.4.0).
	 *
	 * @author Alps BTE
	 * @reason 13-bit Y
	 */
	@Overwrite
	public static long reduceToOne(ColumnRenderView view, LongPredicate skip) {
		int i = 0;
		while (i < view.size && !counts(view.get(i), skip)) {
			i++;
		}
		if (i >= view.size) {
			return 0;
		}
		long top = view.get(i);
		long bottom = top;
		for (; i < view.size; i++) {
			long dataPoint = view.get(i);
			if (!counts(dataPoint, skip)) {
				continue;
			}
			if (RenderDataPointUtil.getYMax(dataPoint) > RenderDataPointUtil.getYMax(top)) {
				top = dataPoint;
			} else if (RenderDataPointUtil.getYMin(dataPoint) < RenderDataPointUtil.getYMin(bottom)) {
				bottom = dataPoint;
			}
		}
		return ExtendedHeight.setRenderMinY(top, RenderDataPointUtil.getYMin(bottom));
	}

	private static boolean counts(long dataPoint, LongPredicate skip) {
		return RenderDataPointReducingList.isDataVisible(dataPoint) && !skip.test(dataPoint);
	}
}
