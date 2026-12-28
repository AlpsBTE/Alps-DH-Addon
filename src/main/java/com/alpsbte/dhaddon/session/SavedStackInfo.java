package com.alpsbte.dhaddon.session;

import com.alpsbte.dhaddon.StackedHorizons;
import com.alpsbte.dhaddon.net.ChannelCodec;
import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The last {@code StackInfo}, kept next to the stack's LODs in DH's save folder.
 *
 * <p>The LODs' heights only make sense with the stack's window base and the layer's offset. Stored with
 * them, the LODs can also be drawn where the server is not there to send either: without it they would
 * start at the world's own minimum Y, too high by the offset in every layer above the first.
 */
final class SavedStackInfo {

	private static final String FILE_NAME = "DistantHorizons.stackinfo";

	private SavedStackInfo() {}

	/** @param message the {@code StackInfo} as the server sent it */
	static void save(File folder, byte[] message) {
		if (folder == null) {
			return;
		}
		try {
			Files.write(folder.toPath().resolve(FILE_NAME), message);
		} catch (IOException e) {
			StackedHorizons.LOGGER.warn("Could not save the stack info in {}", folder, e);
		}
	}

	/** The layer of this dimension in the stack whose LODs the folder holds, or null if it holds none. */
	static StackSession.Match load(File folder, String dimension) {
		if (folder == null) {
			return null;
		}
		Path file = folder.toPath().resolve(FILE_NAME);
		if (!Files.isRegularFile(file)) {
			return null;
		}
		try {
			if (!(ChannelCodec.decode(Files.readAllBytes(file)) instanceof ChannelMessage.StackInfo info)) {
				return null;
			}
			for (ChannelMessage.Stack stack : info.stacks()) {
				// Only a stack window's folder holds stack LODs; see StackSession.saveStackInfo.
				if (!stack.has(ChannelProtocol.Feature.STACK_WINDOW)) {
					continue;
				}
				for (ChannelMessage.Layer layer : stack.layers()) {
					if (layer.dimension().equals(dimension)) {
						return new StackSession.Match(stack, layer);
					}
				}
			}
		} catch (IOException | ChannelCodec.MalformedMessageException e) {
			StackedHorizons.LOGGER.warn("Could not read the saved stack info {}", file, e);
		}
		return null;
	}
}
