package com.alpsbte.dhaddon.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The raw bytes of one addon channel message, in both directions. {@link ChannelCodec} reads and
 * writes the content; Minecraft only carries it. The plugin side is a Bukkit plugin message, which
 * is the same custom payload packet without any extra framing.
 */
public record ChannelPayload(byte[] data) implements CustomPacketPayload {

	public static final Type<ChannelPayload> TYPE = new Type<>(Identifier.parse(ChannelProtocol.CHANNEL));

	public static final StreamCodec<FriendlyByteBuf, ChannelPayload> CODEC = StreamCodec.of(
			(buf, payload) -> buf.writeBytes(payload.data()),
			buf -> {
				byte[] data = new byte[buf.readableBytes()];
				buf.readBytes(data);
				return new ChannelPayload(data);
			});

	@Override
	public Type<ChannelPayload> type() {
		return TYPE;
	}
}
