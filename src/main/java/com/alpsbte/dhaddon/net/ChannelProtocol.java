package com.alpsbte.dhaddon.net;

import java.util.ArrayList;
import java.util.List;

/**
 * Constants of the addon channel. The wire format is specified in
 * {@code docs/addon-channel-protocol.md}, which this addon and the DHSupport
 * plugin both follow. Nothing here is shared code with the plugin.
 */
public final class ChannelProtocol {

	public static final String CHANNEL = "dhsupport:addon";

	/** Protocol versions this addon speaks, sent in {@code Hello}. */
	public static final int MIN_PROTOCOL_VERSION = 1;
	public static final int MAX_PROTOCOL_VERSION = 1;
	public static final String VERSION_RANGE = MIN_PROTOCOL_VERSION + ".." + MAX_PROTOCOL_VERSION;

	/** {@code Welcome.protocol} when the server and the addon have no version in common. */
	public static final int NO_PROTOCOL = 0;

	public static final int TYPE_HELLO = 1;
	public static final int TYPE_WELCOME = 2;
	public static final int TYPE_STACK_INFO = 3;

	public static final int MAX_VERSION_BYTES = 64;
	public static final int MAX_STACK_NAME_BYTES = 64;
	public static final int MAX_DIMENSION_BYTES = 255;
	public static final int MAX_LEVEL_KEY_BYTES = 150;
	public static final int MAX_STACKS = 64;
	public static final int MAX_LAYERS = 64;

	/**
	 * Blocks the stack window covers from {@code windowBase} without {@code EXTENDED_HEIGHT}, and the
	 * {@code windowHeight} of a record that doesn't have the field (protocol 4.3).
	 */
	public static final int WINDOW_HEIGHT = 4095;

	/** The highest {@code windowHeight} with {@code EXTENDED_HEIGHT}: 13-bit Y (protocol section 8). */
	public static final int EXTENDED_WINDOW_HEIGHT = 8191;

	private ChannelProtocol() {}

	/** Is {@code protocol} one this addon offers? {@link #NO_PROTOCOL} is not. */
	public static boolean speaks(int protocol) {
		return protocol >= MIN_PROTOCOL_VERSION && protocol <= MAX_PROTOCOL_VERSION;
	}

	/** Feature bits (protocol section 6). */
	public enum Feature {
		NO_OVERWRITE(0, "no-overwrite"),
		CULLING(1, "culling"),
		NEAR_LODS(2, "near LODs"),
		STACK_WINDOW(3, "stack window"),
		EXTENDED_HEIGHT(4, "extended height");

		private final int mask;
		private final String displayName;

		Feature(int bit, String displayName) {
			this.mask = 1 << bit;
			this.displayName = displayName;
		}

		public int mask() {
			return this.mask;
		}

		public String displayName() {
			return this.displayName;
		}

		public boolean isIn(int features) {
			return (features & this.mask) != 0;
		}

		/** Readable list of a bit set; unknown bits as one hex value. */
		public static String describe(int features) {
			List<String> names = new ArrayList<>();
			int known = 0;
			for (Feature feature : values()) {
				known |= feature.mask;
				if (feature.isIn(features)) {
					names.add(feature.displayName);
				}
			}
			if ((features & ~known) != 0) {
				names.add(String.format("unknown 0x%x", features & ~known));
			}
			return names.isEmpty() ? "none" : String.join(", ", names);
		}
	}
}
