package com.alpsbte.dhaddon.net;

import org.junit.jupiter.api.Test;

import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The byte strings are the example in {@code docs/addon-channel-protocol.md}, section 4.4, each in
 * the direction the client uses it. The plugin's codec is tested against the same bytes ({@code AddonCodecTest}).
 */
class ChannelCodecTest {

	static final String HELLO_HEX = "01" + "0001" + "0001" + "00000007" + "0005302E312E30" + "0005332E332E34";

	static final String WELCOME_HEX = "02" + "0001" + "00000007";

	static final String LAYER1 = "00106D696E6563726166743A746572726131" + "0006546572726131" + "00000000";
	static final String LAYER2 = "00106D696E6563726166743A746572726132" + "0006546572726132" + "00000FC0";

	static final String STACK_FIELDS = "0004616C7073" + "00000007" + "FFFFFFC0" + "000017AF" + "00000000" + "3E800000";

	static final String STACK_INFO_HEX = "03" + "0001" + "005C" + STACK_FIELDS + "0002" + "001E" + LAYER1 + "001E" + LAYER2;

	static final ChannelMessage.Welcome WELCOME = new ChannelMessage.Welcome(1, 7);

	static final ChannelMessage.StackInfo STACK_INFO = new ChannelMessage.StackInfo(List.of(
			new ChannelMessage.Stack("alps", 7, -64, 6063, 0, 0.25f, List.of(
					new ChannelMessage.Layer("minecraft:terra1", "Terra1", 0),
					new ChannelMessage.Layer("minecraft:terra2", "Terra2", 4032)), ChannelProtocol.WINDOW_HEIGHT)));

	static byte[] bytes(String hex) {
		return HexFormat.of().parseHex(hex.toLowerCase());
	}

	@Test
	void encodesDocumentHello() {
		assertArrayEquals(bytes(HELLO_HEX), ChannelCodec.encodeHello(new ChannelMessage.Hello(1, 1, 7, "0.1.0", "3.3.4")));
	}

	/** Protocol 4.5: stack window with extended height, window base -64. */
	static final String EXTENDED_STACK_INFO_HEX = "03000100840004616C70730000001BFFFFFFC0000017AFFFFFFFC0000000000002003100106D696E6563726166743A74657272613100196468732D737461636B3A616C70732D622D36342D683831393100000000003100106D696E6563726166743A74657272613200196468732D737461636B3A616C70732D622D36342D683831393100000FC01FFF";

	@Test
	void decodesExtendedDocumentExample() throws Exception {
		assertArrayEquals(bytes("01" + "0001" + "0001" + "0000001F" + "0005302E312E30" + "0005332E332E34"),
				ChannelCodec.encodeHello(new ChannelMessage.Hello(1, 1, 0x1F, "0.1.0", "3.3.4")));
		ChannelMessage.StackInfo expected = new ChannelMessage.StackInfo(List.of(
				new ChannelMessage.Stack("alps", 0x1B, -64, 6063, -64, 0, List.of(
						new ChannelMessage.Layer("minecraft:terra1", "dhs-stack:alps-b-64-h8191", 0),
						new ChannelMessage.Layer("minecraft:terra2", "dhs-stack:alps-b-64-h8191", 4032)), 8191)));
		ChannelMessage.StackInfo decoded = (ChannelMessage.StackInfo) ChannelCodec.decode(bytes(EXTENDED_STACK_INFO_HEX));
		assertEquals(expected, decoded);
		assertEquals(8191, decoded.stacks().getFirst().usableWindowHeight());
	}

	@Test
	void decodesDocumentExample() throws Exception {
		assertEquals(WELCOME, ChannelCodec.decode(bytes(WELCOME_HEX)));
		assertEquals(STACK_INFO, ChannelCodec.decode(bytes(STACK_INFO_HEX)));
	}

	@Test
	void skipsFieldsAppendedByANewerServer() throws Exception {
		// Each layer record grows by 4 bytes (0x1E -> 0x22), the stack record by 4 + 4, the
		// windowHeight 0FFF and 4 more (0x5C -> 0x6A), and the message gets trailing bytes.
		String newer = "03" + "0001" + "006A" + STACK_FIELDS + "0002"
				+ "0022" + LAYER1 + "DEADBEEF" + "0022" + LAYER2 + "DEADBEEF" + "0FFF" + "12345678" + "CAFE";
		assertEquals(STACK_INFO, ChannelCodec.decode(bytes(newer)));
		assertEquals(WELCOME, ChannelCodec.decode(bytes(WELCOME_HEX + "00000001")));
	}

	@Test
	void unknownTypesAndHelloAreIgnored() throws Exception {
		assertNull(ChannelCodec.decode(bytes(HELLO_HEX)));
		assertNull(ChannelCodec.decode(bytes("04" + "0001")));
		assertNull(ChannelCodec.decode(bytes("FF")));
	}

	@Test
	void emptyStackInfoSwitchesEverythingOff() throws Exception {
		assertEquals(new ChannelMessage.StackInfo(List.of()), ChannelCodec.decode(bytes("030000")));
	}

	@Test
	void rejectsMalformedMessages() {
		for (String hex : List.of(
				"",
				WELCOME_HEX.substring(0, WELCOME_HEX.length() - 2),
				STACK_INFO_HEX.substring(0, 30),
				"03" + "0001" + "0100" + STACK_FIELDS,          // record longer than the message
				"03" + "0041",                                  // 65 stacks
				"03" + "0001" + "0006" + "0041" + "0000" + "00")) { // 65-byte stack name
			assertThrows(ChannelCodec.MalformedMessageException.class, () -> ChannelCodec.decode(bytes(hex)), hex);
		}
	}

	@Test
	void stringLengthIsInBytes() {
		byte[] encoded = ChannelCodec.encodeHello(new ChannelMessage.Hello(1, 1, 0, "ø", ""));
		assertArrayEquals(bytes("01" + "0001" + "0001" + "00000000" + "0002C3B8" + "0000"), encoded);
	}

	@Test
	void encoderEnforcesLimits() {
		assertThrows(IllegalArgumentException.class,
				() -> ChannelCodec.encodeHello(new ChannelMessage.Hello(0x10000, 1, 0, "", "")));
		// Version strings are cut to the limit, so the largest Hello fits the fixed buffer.
		String tooLong = "x".repeat(ChannelProtocol.MAX_VERSION_BYTES + 10);
		assertEquals(1 + 2 + 2 + 4 + 2 * (2 + 64), ChannelCodec.encodeHello(new ChannelMessage.Hello(1, 1, 0, tooLong, tooLong)).length);
		// A missing DH version is sent as an empty string.
		assertEquals(1 + 2 + 2 + 4 + (2 + 64) + 2, ChannelCodec.encodeHello(new ChannelMessage.Hello(1, 1, 0, tooLong, null)).length);
	}

	@Test
	void truncateCutsAtCodePoints() {
		assertEquals("", ChannelCodec.truncate(null, 4));
		assertEquals("abcd", ChannelCodec.truncate("abcdef", 4));
		assertEquals("abc", ChannelCodec.truncate("abcøx", 4));   // ø is 2 bytes: abc + ø = 5
		assertEquals("ab", ChannelCodec.truncate("ab😀", 5));      // the emoji is 4 bytes and one code point
		assertEquals("ab😀", ChannelCodec.truncate("ab😀", 6));
	}
}
