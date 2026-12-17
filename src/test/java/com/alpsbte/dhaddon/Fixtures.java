package com.alpsbte.dhaddon;

import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;

import java.util.HexFormat;
import java.util.List;

/** The production layout: Terra1 at offset 0, Terra2 at offset 4032 under the stack key. */
public final class Fixtures {

	public static final ChannelMessage.Layer TERRA1 = new ChannelMessage.Layer("minecraft:terra1", "Terra1", 0);
	public static final ChannelMessage.Layer TERRA2 = new ChannelMessage.Layer("minecraft:terra2", "dhs-stack:alps-b0", 4032);

	/** Extent -64..6063 in stack Y, as in the protocol document's example. No features. */
	public static final ChannelMessage.Stack ALPS = alps(0);

	/** Protocol 4.5: Terra1 at 0 and Terra2 at 4032, stack window with extended height from -64. */
	public static final byte[] EXTENDED_STACK_INFO = HexFormat.of().parseHex("03000100840004616C70730000001BFFFFFFC0000017AFFFFFFFC0000000000002003100106D696E6563726166743A74657272613100196468732D737461636B3A616C70732D622D36342D683831393100000000003100106D696E6563726166743A74657272613200196468732D737461636B3A616C70732D622D36342D683831393100000FC01FFF");

	private Fixtures() {}

	/** {@link #ALPS} with these features. */
	public static ChannelMessage.Stack alps(int features) {
		return alps(features, -64, 6063, 0, 0);
	}

	public static ChannelMessage.Stack alps(int features, int extentMinY, int extentMaxY, int windowBase, float nearLods) {
		return alps(features, extentMinY, extentMaxY, windowBase, nearLods, ChannelProtocol.WINDOW_HEIGHT);
	}

	public static ChannelMessage.Stack alps(int features, int extentMinY, int extentMaxY, int windowBase, float nearLods, int windowHeight) {
		return new ChannelMessage.Stack("alps", features, extentMinY, extentMaxY, windowBase, nearLods, List.of(TERRA1, TERRA2), windowHeight);
	}
}
