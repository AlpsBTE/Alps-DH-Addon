package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.HookStats;
import com.alpsbte.dhaddon.feature.StackCulling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.render.CameraZoom;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Zoom detail across stack layers (protocol features {@code STACK_WINDOW} and {@code CULLING}).
 *
 * <p>Zoomed in, DH raises the LOD detail only up to the distance where the view leaves the level's Y range
 * ({@code DH: CameraZoom.update}, since 3.4.1). That range is a single world's, so once the whole view
 * pointed above the horizon, the higher layer's terrain fell back to unzoomed detail. Here the range is the
 * culling box of the stack.
 *
 * <p>Not a {@code getMaxHeight} override on the level: DH's clouds, fade and near clip read that value
 * as an absolute Y, and its fog as a scale. DH 3.4.0 has no such limit, so there the hooks find nothing and that is fine.
 */
@Mixin(CameraZoom.class)
public abstract class CameraZoomMixin {

	private static final String LEVEL = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;";

	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = LEVEL + "getMinHeight()I"))
	private int stackedHorizons$stackMinY(IClientLevelWrapper level, Operation<Integer> original) {
		StackCulling.YRange range = stackedHorizons$range(level);
		if (range == null) {
			return original.call(level);
		}
		HookStats.ZOOM_RANGE_OVERRIDDEN.increment();
		return range.min();
	}

	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = LEVEL + "getMaxHeight()I"))
	private int stackedHorizons$stackHeight(IClientLevelWrapper level, Operation<Integer> original) {
		StackCulling.YRange range = stackedHorizons$range(level);
		return range == null ? original.call(level) : range.max() - range.min();
	}

	/** DH's {@code getMaxHeight} is the number of blocks above the minimum Y, not a Y. */
	@Unique
	private static StackCulling.YRange stackedHorizons$range(IClientLevelWrapper level) {
		int minY = level.getMinHeight();
		return StackCulling.activeRange(minY, minY + level.getMaxHeight());
	}
}
