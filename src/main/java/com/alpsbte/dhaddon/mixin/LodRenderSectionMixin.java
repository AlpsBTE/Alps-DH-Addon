package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.HookStats;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps a coarser section on screen until the finer ones have real data. Always active, needs nothing from the server.
 *
 * <p>Since 3.5.0 DH waits until the finer sections have as much terrain as the coarser one
 * ({@code DH: LodQuadTree.isWaitingForTerrain}), but it also counts placeholders: columns stretched from an even
 * coarser section ({@code DOWN_SAMPLED}). Here they count as empty. DH 3.4 has no such wait, so there the hook
 * finds nothing.
 */
@Mixin(LodRenderSection.class)
public abstract class LodRenderSectionMixin {

	@WrapOperation(method = "countTerrainColumns", at = @At(value = "INVOKE",
			target = "Lcom/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2;getColumnAtRelPos(II)Lit/unimi/dsi/fastutil/longs/LongArrayList;"))
	private static LongArrayList alpsDhAddon$placeholderIsNoTerrain(FullDataSourceV2 section, int x, int z, Operation<LongArrayList> original) {
		if (section.columnGenerationSteps.getByte(FullDataSourceV2.relativePosToIndex(x, z)) != EDhApiWorldGenerationStep.DOWN_SAMPLED.value) {
			return original.call(section, x, z);
		}
		HookStats.PLACEHOLDER_COLUMNS_IGNORED.increment();
		return LongArrayList.of();
	}
}
