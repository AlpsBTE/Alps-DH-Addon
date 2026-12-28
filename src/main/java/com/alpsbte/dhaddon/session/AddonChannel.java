package com.alpsbte.dhaddon.session;

import com.alpsbte.dhaddon.StackedHorizons;
import com.alpsbte.dhaddon.compat.FeatureCheck;
import com.alpsbte.dhaddon.compat.SelfCheck;
import com.alpsbte.dhaddon.net.ChannelCodec;
import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelPayload;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.seibel.distanthorizons.api.DhApi;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.util.HexFormat;

/**
 * Client side of the addon channel ({@code docs/addon-channel-protocol.md}, section 5.1).
 *
 * <p>The server never speaks first. We send {@code Hello} once the server has registered the
 * channel: at join if it already has, and again whenever it registers the channel again, which is
 * what a server switch behind a proxy looks like. Every new play session starts from scratch.
 */
public final class AddonChannel {

	private static final String ADDON_VERSION = FabricLoader.getInstance().getModContainer("stacked-horizons")
			.map(container -> container.getMetadata().getVersion().getFriendlyString())
			.orElse("unknown");

	/** Bytes of a malformed message written to the log. */
	private static final int LOGGED_BYTES = 64;

	private AddonChannel() {}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(ChannelPayload.TYPE, ChannelPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ChannelPayload.TYPE, ChannelPayload.CODEC);

		// Called on the render thread.
		ClientPlayNetworking.registerGlobalReceiver(ChannelPayload.TYPE, (payload, context) -> receive(payload.data()));

		ClientPlayConnectionEvents.INIT.register((listener, client) -> StackSession.reset());
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> StackSession.reset());

		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			if (!StackSession.helloSent()) {
				sendHello("join");
			}
		});

		ServerboundPlayChannelEvents.REGISTER.register((listener, sender, client, channels) -> {
			if (channels.contains(ChannelPayload.TYPE.id())) {
				client.execute(() -> sendHello("channel registered"));
			}
		});
	}

	/**
	 * Also used by {@code /dhaddon reconnect}. Returns false if there is no connection, or the server
	 * has not registered the channel: a hello it can't answer would only leave us waiting.
	 */
	public static boolean sendHello(String reason) {
		if (!ClientPlayNetworking.canSend(ChannelPayload.TYPE)) {
			StackedHorizons.LOGGER.debug("No Hello ({}): the server has not registered the addon channel", reason);
			return false;
		}
		ChannelMessage.Hello hello = new ChannelMessage.Hello(
				ChannelProtocol.MIN_PROTOCOL_VERSION,
				ChannelProtocol.MAX_PROTOCOL_VERSION,
				availableFeatures(),
				ADDON_VERSION,
				DhApi.getModVersion());
		try {
			ClientPlayNetworking.send(new ChannelPayload(ChannelCodec.encodeHello(hello)));
		} catch (IllegalStateException e) {
			StackedHorizons.LOGGER.warn("Could not send Hello ({}): {}", reason, e.getMessage());
			return false;
		}
		StackSession.onHelloSent(hello);
		StackedHorizons.LOGGER.info("Hello sent ({}): protocol {}..{}, offered {}", reason,
				hello.minProtocol(), hello.maxProtocol(), ChannelProtocol.Feature.describe(hello.features()));
		return true;
	}

	/**
	 * DH finished its setup, which culling and near LODs need. A hello sent before that offered
	 * neither, and the server only enables what was offered, so offer them now.
	 */
	public static void onDhReady() {
		Minecraft.getInstance().execute(() -> {
			ChannelMessage.Hello last = StackSession.snapshot().lastHello();
			if (last != null && last.features() != availableFeatures()) {
				sendHello("DH ready");
			}
		});
	}

	public static int availableFeatures() {
		return FeatureCheck.available(SelfCheck.lastResults(), StackedHorizons.culling() != null, DhApi.Delayed.configs != null);
	}

	/** Why this client can't use the feature now, or null if it can. */
	public static String unavailableReason(ChannelProtocol.Feature feature) {
		return FeatureCheck.unavailableReason(feature, SelfCheck.lastResults(), StackedHorizons.culling() != null, DhApi.Delayed.configs != null);
	}

	private static void receive(byte[] data) {
		ChannelMessage message;
		try {
			message = ChannelCodec.decode(data);
		} catch (ChannelCodec.MalformedMessageException e) {
			// A payload can be up to about 1 MiB; the first bytes are enough to see what it was.
			StackedHorizons.LOGGER.warn("Ignoring malformed addon message ({}), {} bytes: {}{}", e.getMessage(), data.length,
					HexFormat.of().formatHex(data, 0, Math.min(data.length, LOGGED_BYTES)), data.length > LOGGED_BYTES ? "..." : "");
			return;
		}

		switch (message) {
			case ChannelMessage.Welcome welcome -> StackSession.onWelcome(welcome);
			case ChannelMessage.StackInfo stackInfo -> StackSession.onStackInfo(stackInfo, data);
			case null, default -> StackedHorizons.LOGGER.debug("Ignoring addon message of type {}", data.length > 0 ? Byte.toUnsignedInt(data[0]) : -1);
		}
	}

	public static String addonVersion() {
		return ADDON_VERSION;
	}
}
