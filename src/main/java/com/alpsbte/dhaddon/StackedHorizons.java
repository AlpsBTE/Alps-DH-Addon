package com.alpsbte.dhaddon;

import com.alpsbte.dhaddon.command.AddonCommand;
import com.alpsbte.dhaddon.compat.SelfCheck;
import com.alpsbte.dhaddon.feature.NearLods;
import com.alpsbte.dhaddon.feature.StackCulling;
import com.alpsbte.dhaddon.session.AddonChannel;
import com.alpsbte.dhaddon.session.StackSession;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelLoadEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelUnloadEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point: startup self-check, DH event binds, the culling override and {@code /dhaddon}. */
public final class StackedHorizons implements ClientModInitializer {

	public static final Logger LOGGER = LoggerFactory.getLogger("Stacked Horizons");

	private static volatile StackCulling culling;

	@Override
	public void onInitializeClient() {
		for (SelfCheck.Result result : SelfCheck.run()) {
			if (result.ok()) {
				LOGGER.info("Hook {}", result.describe());
			} else {
				LOGGER.warn("Hook {}. The feature will not work.", result.describe());
			}
		}

		AddonChannel.register();

		// One-time event: if DH already finished its setup, DH fires the handler on bind.
		DhApi.events.bind(DhApiAfterDhInitEvent.class, new DhApiAfterDhInitEvent() {
			@Override
			public void afterDistantHorizonsInit(DhApiEventParam<Void> input) {
				onDhReady();
			}
		});

		// DH fires this when it creates the DH level, before it builds any buffers for it. On a
		// DHSupport server the wrapper is the keyed one, so its identifier is the server level key.
		DhApi.events.bind(DhApiLevelLoadEvent.class, new DhApiLevelLoadEvent() {
			@Override
			public void onLevelLoad(DhApiEventParam<DhApiLevelLoadEvent.EventParam> input) {
				if (input.value.levelWrapper instanceof IClientLevelWrapper level) {
					StackSession.onLevelLoad(level, level.getDhSaveFolder());
				}
			}
		});

		DhApi.events.bind(DhApiLevelUnloadEvent.class, new DhApiLevelUnloadEvent() {
			@Override
			public void onLevelUnload(DhApiEventParam<DhApiLevelUnloadEvent.EventParam> input) {
				if (input.value.levelWrapper instanceof IClientLevelWrapper level) {
					StackSession.onLevelUnload(level);
				}
			}
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> AddonCommand.register(dispatcher));
	}

	private static void onDhReady() {
		try {
			StackCulling frustum = new StackCulling();
			DhApi.overrides.bind(IDhApiCullingFrustum.class, frustum);
			culling = frustum;
			LOGGER.info("Culling override bound ({})", dhVersion());
		} catch (RuntimeException e) {
			LOGGER.warn("Could not bind the culling override; culling stays DH default", e);
		}
		// A StackInfo that arrived before DH was ready couldn't be applied yet.
		NearLods.refresh();
		AddonChannel.onDhReady();
	}

	public static String dhVersion() {
		return "DH " + DhApi.getModVersion() + " (API " + DhApi.getApiMajorVersion() + "." + DhApi.getApiMinorVersion()
				+ "." + DhApi.getApiPatchVersion() + ", protocol " + DhApi.getNetworkProtocolVersion() + ")";
	}

	/** Makes DH rebuild every buffer from its local data, for settings baked into buffers. No re-download. */
	public static String clearRenderCache() {
		if (DhApi.Delayed.renderProxy == null) {
			return "DH not initialised, no rebuild.";
		}
		DhApiResult<Boolean> result = DhApi.Delayed.renderProxy.clearRenderDataCache();
		return result.success ? "DH render cache cleared, LODs rebuild now." : "Render cache not cleared: " + result.message;
	}

	/** Null until DH is ready, or if binding failed. */
	public static StackCulling culling() {
		return culling;
	}
}
