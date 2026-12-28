package com.alpsbte.dhaddon.mixin;

import com.alpsbte.dhaddon.feature.HookStats;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.alpsbte.dhaddon.session.StackSession;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper;
import com.seibel.distanthorizons.core.level.DhClientServerLevel;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Window base (protocol feature {@code STACK_WINDOW}).
 *
 * <p>All rendered Y values are relative to this getter. In a level whose server level key is the
 * announced stack key, the server's LODs start at the stack window's base, so the getter returns that
 * base in the level's own Y ({@code windowBase - offset}, protocol 5.2). Only such levels: they hold
 * stack data and nothing else, so the override can never shift single-world data (protocol 5.2).
 *
 * <p>DH bakes the value into each buffer's position when it builds the buffer
 * ({@code DH: LodBufferContainer.tryMakeAndUploadBuffersAsync},
 * {@code new DhBlockPos(x, getMinHeight(), z)}), so a change only shows on buffers built after it.
 * The server's base is part of the level key, so it is known when the level loads, before DH builds
 * any buffers. The keyed wrapper DH uses on a DHSupport server ({@code ServerKeyedClientLevelWrapper})
 * inherits the method, so one mixin covers both.
 *
 * <p>Other callers see the new value too: the culling box, cave culling, tinting and the terrain
 * data API. None of them stores data. Stored and network LOD data is relative to the chunk's own
 * minimum Y ({@code DH: LodDataBuilder.createFromChunk} uses {@code chunkWrapper.getInclusiveMinBuildHeight()}),
 * so the override only moves rendering.
 *
 * <p>On an integrated server DH's level load event only covers the server side. {@code setDhLevel} is
 * where DH attaches the client level there ({@code DH: DhClientServerWorld.getOrLoadLevel}). At HEAD the
 * layer is known before DH ticks the level and builds buffers.
 */
@Mixin(ClientLevelWrapper.class)
public abstract class ClientLevelWrapperMixin {

	@ModifyReturnValue(method = "getMinHeight", at = @At("RETURN"))
	private int stackedHorizons$windowBase(int original) {
		// Hot path: without a stack window this is one volatile read.
		StackSession.ActiveLayer layer = StackSession.layerFor(this, ChannelProtocol.Feature.STACK_WINDOW);
		if (layer == null) {
			return original;
		}
		HookStats.MIN_HEIGHT_OVERRIDDEN.increment();
		return layer.windowBaseInLevel();
	}

	@Inject(method = "setDhLevel", at = @At("HEAD"))
	private void stackedHorizons$integratedLevelLoad(IDhLevel dhLevel, CallbackInfo ci) {
		if (dhLevel instanceof DhClientServerLevel level) {
			// The server wrapper's folder: DH's integrated save structure only accepts server wrappers.
			StackSession.onLevelLoad((IClientLevelWrapper) this, level.getServerLevelWrapper().getDhSaveFolder());
		}
	}
}
