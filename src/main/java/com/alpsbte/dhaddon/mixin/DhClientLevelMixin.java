package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.HookStats;
import com.alpsbte.dhaddon.session.StackSession;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.seibel.distanthorizons.core.level.DhClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No overwrite (protocol feature {@code NO_OVERWRITE}).
 *
 * <p>DH asks this method before turning a received vanilla chunk into an LOD
 * ({@code DH: api/internal/SharedApi.java:273}). Returning false for a stack layer means the
 * client never replaces the server's combined LOD with its own single-world one. Active only
 * where the server enabled {@code NO_OVERWRITE}: the plugin then stops marking and repairing
 * those sections, so both sides switch together.
 */
@Mixin(DhClientLevel.class)
public abstract class DhClientLevelMixin {

	@ModifyReturnValue(method = "shouldProcessChunkUpdate", at = @At("RETURN"))
	private boolean stackedHorizons$skipOwnLodBuilding(boolean original) {
		if (original && StackSession.isEnabled(((DhClientLevel) (Object) this).levelWrapper, ChannelProtocol.Feature.NO_OVERWRITE)) {
			HookStats.CHUNK_UPDATES_SKIPPED.increment();
			return false;
		}
		return original;
	}
}
