package com.alpsbte.dhaddon.net;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Wire format of the addon channel (protocol section 3): big-endian; strings are a u16 byte length
 * plus UTF-8; list items are records with a u16 byte length. Readers skip bytes after the fields
 * they know, both at the end of a message and at the end of a record, so the server can append
 * fields without a new protocol version.
 *
 * <p>Only the client's directions: it encodes {@code Hello} and decodes {@code Welcome} and
 * {@code StackInfo}. Plain Java on purpose: no Minecraft classes, so it is unit-tested without a game.
 */
public final class ChannelCodec {

	/** The server sent something this codec cannot read. */
	public static final class MalformedMessageException extends Exception {
		public MalformedMessageException(String message) {
			super(message);
		}
	}

	/** Type, two u16 protocol versions, features, and two strings at their limit. */
	private static final int MAX_HELLO_BYTES = 1 + 2 + 2 + 4 + 2 * (2 + ChannelProtocol.MAX_VERSION_BYTES);

	private ChannelCodec() {}

	/** The version strings are for display only, so they are cut to the protocol limit rather than fail. */
	public static byte[] encodeHello(ChannelMessage.Hello hello) {
		ByteBuffer out = ByteBuffer.allocate(MAX_HELLO_BYTES);
		out.put((byte) ChannelProtocol.TYPE_HELLO);
		putU16(out, hello.minProtocol());
		putU16(out, hello.maxProtocol());
		out.putInt(hello.features());
		putString(out, truncate(hello.addonVersion(), ChannelProtocol.MAX_VERSION_BYTES), ChannelProtocol.MAX_VERSION_BYTES);
		putString(out, truncate(hello.dhVersion(), ChannelProtocol.MAX_VERSION_BYTES), ChannelProtocol.MAX_VERSION_BYTES);
		byte[] bytes = new byte[out.position()];
		out.get(0, bytes);
		return bytes;
	}

	/**
	 * @return null for a message type this addon does not read; such messages are ignored, so the
	 *         server can add messages without a new protocol version
	 */
	public static ChannelMessage decode(byte[] data) throws MalformedMessageException {
		ByteBuffer in = ByteBuffer.wrap(data);
		try {
			if (!in.hasRemaining()) {
				throw new MalformedMessageException("empty message");
			}
			return switch (Byte.toUnsignedInt(in.get())) {
				case ChannelProtocol.TYPE_WELCOME -> new ChannelMessage.Welcome(u16(in), in.getInt());
				case ChannelProtocol.TYPE_STACK_INFO -> stackInfo(in);
				default -> null;
			};
		} catch (BufferUnderflowException e) {
			throw new MalformedMessageException("message ends early");
		}
	}

	/** Cuts a display string to at most {@code maxBytes} of UTF-8, at a code point boundary. */
	static String truncate(String value, int maxBytes) {
		String result = value == null ? "" : value;
		while (result.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
			result = result.substring(0, result.offsetByCodePoints(result.length(), -1));
		}
		return result;
	}

	private static ChannelMessage.StackInfo stackInfo(ByteBuffer in) throws MalformedMessageException {
		int stackCount = count(in, ChannelProtocol.MAX_STACKS);
		List<ChannelMessage.Stack> stacks = new ArrayList<>(stackCount);
		for (int i = 0; i < stackCount; i++) {
			ByteBuffer stack = record(in);
			String name = string(stack, ChannelProtocol.MAX_STACK_NAME_BYTES);
			int features = stack.getInt();
			int extentMinY = stack.getInt();
			int extentMaxY = stack.getInt();
			int windowBase = stack.getInt();
			float nearLods = stack.getFloat();
			int layerCount = count(stack, ChannelProtocol.MAX_LAYERS);
			List<ChannelMessage.Layer> layers = new ArrayList<>(layerCount);
			for (int j = 0; j < layerCount; j++) {
				ByteBuffer layer = record(stack);
				layers.add(new ChannelMessage.Layer(string(layer, ChannelProtocol.MAX_DIMENSION_BYTES),
						string(layer, ChannelProtocol.MAX_LEVEL_KEY_BYTES), layer.getInt()));
			}
			// Appended in protocol 4.3: a record from an older plugin ends before it.
			int windowHeight = stack.remaining() >= 2 ? u16(stack) : ChannelProtocol.WINDOW_HEIGHT;
			stacks.add(new ChannelMessage.Stack(name, features, extentMinY, extentMaxY, windowBase, nearLods, layers, windowHeight));
		}
		return new ChannelMessage.StackInfo(stacks);
	}

	private static int u16(ByteBuffer in) {
		return Short.toUnsignedInt(in.getShort());
	}

	private static int count(ByteBuffer in, int max) throws MalformedMessageException {
		int count = u16(in);
		if (count > max) {
			throw new MalformedMessageException(count + " items, at most " + max + " allowed");
		}
		return count;
	}

	private static String string(ByteBuffer in, int maxBytes) throws MalformedMessageException {
		int length = u16(in);
		if (length > maxBytes) {
			throw new MalformedMessageException("string of " + length + " bytes, at most " + maxBytes + " allowed");
		}
		byte[] bytes = new byte[length];
		in.get(bytes);
		return new String(bytes, StandardCharsets.UTF_8);
	}

	/** The record body as its own buffer; {@code in} moves past the whole record. */
	private static ByteBuffer record(ByteBuffer in) throws MalformedMessageException {
		int length = u16(in);
		if (length > in.remaining()) {
			throw new MalformedMessageException("record of " + length + " bytes, only " + in.remaining() + " left");
		}
		ByteBuffer body = in.slice(in.position(), length);
		in.position(in.position() + length);
		return body;
	}

	private static void putU16(ByteBuffer out, int value) {
		if (value < 0 || value > 0xFFFF) {
			throw new IllegalArgumentException(value + " does not fit in a u16");
		}
		out.putShort((short) value);
	}

	private static void putString(ByteBuffer out, String value, int maxBytes) {
		byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > maxBytes) {
			throw new IllegalArgumentException("\"" + value + "\" is longer than " + maxBytes + " bytes");
		}
		putU16(out, bytes.length);
		out.put(bytes);
	}
}
