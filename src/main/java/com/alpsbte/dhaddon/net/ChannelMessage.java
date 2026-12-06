package com.alpsbte.dhaddon.net;

import com.alpsbte.dhaddon.feature.ExtendedHeight;

import java.util.List;

/** Messages on the addon channel (protocol section 4). Encoded and decoded by {@link ChannelCodec}. */
public sealed interface ChannelMessage {

	/** Client to server: our protocol range and the features we can use on this client. */
	record Hello(int minProtocol, int maxProtocol, int features, String addonVersion, String dhVersion)
			implements ChannelMessage {}

	/**
	 * Server to client, the answer to every {@link Hello}.
	 *
	 * @param protocol the version both sides use, or {@link ChannelProtocol#NO_PROTOCOL}
	 * @param features what the plugin build implements, for display only
	 */
	record Welcome(int protocol, int features) implements ChannelMessage {}

	/** Server to client: every stack we may act on. Replaces the previous one. */
	record StackInfo(List<Stack> stacks) implements ChannelMessage {
		public StackInfo {
			stacks = List.copyOf(stacks);
		}
	}

	/**
	 * One stack. Y values are stack Y.
	 *
	 * @param features enabled for us in this stack; no other bit may be used here
	 * @param extentMinY lowest stack Y with terrain (inclusive)
	 * @param extentMaxY highest stack Y with terrain (inclusive)
	 * @param windowBase only meaningful with {@link ChannelProtocol.Feature#STACK_WINDOW}
	 * @param nearLods only meaningful with {@link ChannelProtocol.Feature#NEAR_LODS}
	 * @param layers bottom to top
	 * @param windowHeight as the server sent it; use {@link #usableWindowHeight()}
	 */
	record Stack(String name, int features, int extentMinY, int extentMaxY, int windowBase, float nearLods,
			List<Layer> layers, int windowHeight) {
		public Stack {
			layers = List.copyOf(layers);
		}

		/**
		 * Blocks the window covers from {@code windowBase}: the server's {@code windowHeight}, at most
		 * {@value ExtendedHeight#MAX_Y}, with {@code EXTENDED_HEIGHT}; {@value ChannelProtocol#WINDOW_HEIGHT} without.
		 */
		public int usableWindowHeight() {
			return has(ChannelProtocol.Feature.EXTENDED_HEIGHT) ? Math.clamp(this.windowHeight, 1, ExtendedHeight.MAX_Y) : ChannelProtocol.WINDOW_HEIGHT;
		}

		public boolean has(ChannelProtocol.Feature feature) {
			return feature.isIn(this.features);
		}
	}

	/**
	 * @param dimension the level's dimension key, e.g. {@code minecraft:terra2}
	 * @param levelKey the DH level key the server announces to us for this world
	 * @param offset stack Y = world Y + offset
	 */
	record Layer(String dimension, String levelKey, int offset) {

		/** Does this layer apply to a DH level with this dimension and server level key? (protocol 5.2) */
		public boolean matches(String dimension, String serverLevelKey) {
			return this.levelKey.equals(serverLevelKey) && this.dimension.equals(dimension);
		}

		/** A stack Y in this layer's own Y ({@code stackY - offset}, protocol 5.2), clamped to the int range. */
		public int toLevelY(long stackY) {
			return Math.clamp(stackY - this.offset, Integer.MIN_VALUE, Integer.MAX_VALUE);
		}
	}
}
