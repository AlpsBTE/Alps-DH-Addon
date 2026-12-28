package com.alpsbte.dhaddon.session;

import com.alpsbte.dhaddon.StackedHorizons;
import com.alpsbte.dhaddon.feature.NearLods;
import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.seibel.distanthorizons.core.level.IServerKeyedClientLevel;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;

import java.io.File;

/**
 * What the server told us on the addon channel during this play session, and which stack layer
 * the loaded DH level belongs to (protocol section 5).
 *
 * <p>A layer applies to a DH level only when both its dimension and the server level key match
 * (section 5.2). The level key carries every setting that shapes buffers or stored data, so a
 * level holding single-world data never gets stack settings.
 *
 * <p>Writers are synchronized: network handlers run on the render thread, DH fires level events
 * from its own threads. {@link #active()} is one volatile read for the hot paths.
 */
public final class StackSession {

	/** The stack layer of the loaded DH level. */
	public record ActiveLayer(IClientLevelWrapper level, ChannelMessage.Stack stack, ChannelMessage.Layer layer) {

		/** Is the feature enabled for us in this stack? */
		public boolean has(ChannelProtocol.Feature feature) {
			return this.stack.has(feature);
		}

		/**
		 * The stack window's base in the level's own Y, {@code windowBase - offset} (protocol 5.2),
		 * so that this layer's LODs line up with its vanilla chunks. Only
		 * meaningful with {@code STACK_WINDOW}.
		 */
		public int windowBaseInLevel() {
			return this.layer.toLevelY(this.stack.windowBase());
		}

		/** Is this the given layer of the given stack? Stacks are identified by name. */
		public boolean is(ChannelMessage.Stack stack, ChannelMessage.Layer layer) {
			return this.layer.equals(layer) && this.stack.name().equals(stack.name());
		}
	}

	/** Matched part of a {@code StackInfo}, without the level. */
	record Match(ChannelMessage.Stack stack, ChannelMessage.Layer layer) {}

	public enum Status {
		/** The server has not announced the channel (yet): not a DHSupport server, or too old. */
		NO_CHANNEL,
		HELLO_SENT,
		CONNECTED,
		/**
		 * {@code Welcome} with a protocol this addon doesn't speak: inactive until a later Welcome with
		 * one it does (next session, channel re-registration, or {@code /dhaddon reconnect}).
		 */
		INCOMPATIBLE
	}

	/**
	 * A consistent view of the session, for the commands.
	 *
	 * @param welcome null before the first answer
	 * @param lastHello null before the first hello
	 * @param stackInfo null until the server sent one
	 * @param active null when the loaded level is not a stack layer
	 */
	public record Snapshot(Status status, ChannelMessage.Welcome welcome, ChannelMessage.Hello lastHello, int helloCount,
			ChannelMessage.StackInfo stackInfo, boolean levelLoaded, ActiveLayer active) {}

	private static final Object LOCK = new Object();

	private static Status status = Status.NO_CHANNEL;
	private static ChannelMessage.Hello lastHello;
	private static int helloCount;
	private static ChannelMessage.Welcome welcome;
	private static ChannelMessage.StackInfo stackInfo;
	/** {@link #stackInfo} as received, for {@link SavedStackInfo}. */
	private static byte[] stackInfoData;

	/** The DH client level loaded now, from DH's level events. Null between levels. */
	private static IClientLevelWrapper loadedLevel;

	/** The layer {@link SavedStackInfo} gives for {@link #loadedLevel} if that has no server level key; otherwise null. */
	private static Match savedLayer;

	private static volatile ActiveLayer active;

	/**
	 * The loaded level and the window base its buffers were built with (null: the level's own minimum
	 * Y), to notice a change while it stays loaded. Not a copy of {@link #active}: that goes null for a
	 * moment on a session reset (proxy switch), while the buffers keep their base.
	 */
	private static IClientLevelWrapper builtLevel;
	private static Integer builtBase;

	private StackSession() {}

	/** Null when the loaded level is not part of a stack the server announced. */
	public static ActiveLayer active() {
		return active;
	}

	/**
	 * Is the feature enabled for this DH level wrapper? For hooks on hot paths: the common case
	 * (no stack) is one volatile read. Identity first; otherwise the same dimension and server
	 * level key, which survives DH re-creating the wrapper for the same level.
	 */
	public static boolean isEnabled(Object levelWrapper, ChannelProtocol.Feature feature) {
		return layerFor(levelWrapper, feature) != null;
	}

	/** Like {@link #isEnabled}, but returns the layer, from the same single read of the active one. */
	public static ActiveLayer layerFor(Object levelWrapper, ChannelProtocol.Feature feature) {
		ActiveLayer current = active;
		if (current == null || levelWrapper == null || !current.has(feature)) {
			return null;
		}
		if (current.level() == levelWrapper) {
			return current;
		}
		return levelWrapper instanceof IServerKeyedClientLevel keyed
				&& current.layer().matches(keyed.getDimensionName(), keyed.getServerLevelKey()) ? current : null;
	}

	public static Snapshot snapshot() {
		synchronized (LOCK) {
			return new Snapshot(status, welcome, lastHello, helloCount, stackInfo, loadedLevel != null, active);
		}
	}

	/** New play session or disconnect: nothing from the previous server carries over (section 5.1). */
	static void reset() {
		synchronized (LOCK) {
			status = Status.NO_CHANNEL;
			lastHello = null;
			helloCount = 0;
			welcome = null;
			stackInfo = null;

			if (!(loadedLevel instanceof IServerKeyedClientLevel)) {
				loadedLevel = null;
				savedLayer = null;
			}
			updateActive("session reset");
		}
	}

	static boolean helloSent() {
		synchronized (LOCK) {
			return helloCount > 0;
		}
	}

	static void onHelloSent(ChannelMessage.Hello hello) {
		synchronized (LOCK) {
			lastHello = hello;
			helloCount++;
			// A repeated hello keeps the current state until its Welcome replaces it, so features
			// don't flicker off while the answer is on its way.
			if (status == Status.NO_CHANNEL) {
				status = Status.HELLO_SENT;
			}
		}
	}

	static void onWelcome(ChannelMessage.Welcome message) {
		synchronized (LOCK) {
			// The server sends a StackInfo right after every Welcome. Keep the old one until then, so
			// a repeated hello doesn't switch features off for a moment; drop it only if the protocol
			// changes or there is none.
			if (welcome == null || welcome.protocol() != message.protocol()) {
				stackInfo = null;
			}
			welcome = message;
			// NO_PROTOCOL (0) is below the range. A version we never offered is not ours to read either:
			// its StackInfo layout may differ, and the codec would skip the difference silently.
			if (!ChannelProtocol.speaks(message.protocol())) {
				stackInfo = null;
				status = Status.INCOMPATIBLE;
				StackedHorizons.LOGGER.warn("The server chose addon protocol {}, this addon speaks {}. Addon features stay off on this server.",
						message.protocol(), ChannelProtocol.VERSION_RANGE);
			} else {
				status = Status.CONNECTED;
				StackedHorizons.LOGGER.info("Addon channel connected, protocol {}, server implements: {}",
						message.protocol(), ChannelProtocol.Feature.describe(message.features()));
			}
			updateActive("welcome");
		}
	}

	/** @param data the message as received */
	static void onStackInfo(ChannelMessage.StackInfo message, byte[] data) {
		synchronized (LOCK) {
			if (status != Status.CONNECTED) {
				StackedHorizons.LOGGER.warn("Ignoring StackInfo received in state {}", status);
				return;
			}
			stackInfo = message;
			stackInfoData = data;
			StackedHorizons.LOGGER.info("StackInfo: {} stack(s)", message.stacks().size());
			updateActive("stack info");
			saveStackInfo();
		}
	}

	/**
	 * Called before DH builds any buffers for the level.
	 *
	 * @param saveFolder where DH keeps the level's LODs. A level without a server level key can't be
	 *        matched to the server's stacks; its layer comes from the stack info saved there, if any.
	 */
	public static void onLevelLoad(IClientLevelWrapper level, File saveFolder) {
		synchronized (LOCK) {
			loadedLevel = level;
			savedLayer = level instanceof IServerKeyedClientLevel ? null : SavedStackInfo.load(saveFolder, level.getDimensionName());
			updateActive("level load");
			saveStackInfo();
		}
	}

	public static void onLevelUnload(IClientLevelWrapper level) {
		synchronized (LOCK) {
			// Identity: DH may load the next level before it unloads the previous one.
			if (loadedLevel == level) {
				loadedLevel = null;
				savedLayer = null;
				updateActive("level unload");
			}
		}
	}

	/**
	 * The stack and layer whose dimension and level key both match, or null (protocol 5.2).
	 * A dimension is in at most one layer, so the first match is the only one.
	 */
	static Match findLayer(ChannelMessage.StackInfo info, String dimension, String serverLevelKey) {
		if (info == null || dimension == null || serverLevelKey == null) {
			return null;
		}
		for (ChannelMessage.Stack stack : info.stacks()) {
			for (ChannelMessage.Layer layer : stack.layers()) {
				if (layer.matches(dimension, serverLevelKey)) {
					return new Match(stack, layer);
				}
			}
		}
		return null;
	}

	/** Caller holds {@link #LOCK}. */
	private static void updateActive(String reason) {
		IClientLevelWrapper level = loadedLevel;
		Match match = level instanceof IServerKeyedClientLevel keyed
				? findLayer(stackInfo, level.getDimensionName(), keyed.getServerLevelKey()) : savedLayer;
		ActiveLayer next = match != null ? new ActiveLayer(level, match.stack(), match.layer()) : null;

		ActiveLayer previous = active;
		active = next;
		// Settings read every frame follow at once: in or out of the stack, or a new value.
		NearLods.refresh();

		// The window base is baked into each buffer when DH builds it. It is part of
		// the level key, so a loaded level normally never sees it change: a new level loads, and DH
		// builds its buffers after the load event. If it changes anyway, or arrives after the level
		// loaded, rebuild from the local data. Not when it goes away: that is a disconnect, a session
		// reset before the same StackInfo comes again, or a StackInfo whose level init moves DH to
		// another level next, so a rebuild would be wasted.
		Integer windowBase = windowBase(next);
		if (level != builtLevel) {
			builtLevel = level;
			builtBase = windowBase;
		} else if (level != null && windowBase != null && !windowBase.equals(builtBase)) {
			StackedHorizons.LOGGER.warn("Window base of the loaded level changed from {} to {} ({}), rebuilding", builtBase, windowBase, reason);
			builtBase = windowBase;
			StackedHorizons.clearRenderCache();
		}

		if (sameLayer(previous, next)) {
			// Same level and layer; the stack's settings may still have changed.
			return;
		}
		if (next != null) {
			StackedHorizons.LOGGER.info("Level {} is layer {} (offset {}) of stack {}, enabled: {} ({})",
					next.layer().levelKey(), next.layer().dimension(), next.layer().offset(), next.stack().name(),
					ChannelProtocol.Feature.describe(next.stack().features()), reason);
		} else if (previous != null) {
			StackedHorizons.LOGGER.info("Level {} is no longer a stack layer ({})", previous.layer().levelKey(), reason);
		}
	}

	/**
	 * Keeps the stack info with the stack's LODs. Only for a level matched by its server level key: a
	 * layer that was read from there is not written back. Caller holds {@link #LOCK}.
	 */
	private static void saveStackInfo() {
		if (savedLayer == null && active != null && active.has(ChannelProtocol.Feature.STACK_WINDOW)) {
			SavedStackInfo.save(active.level().getDhSaveFolder(), stackInfoData);
		}
	}

	/** The window base the layer's buffers are built with, or null without a stack window. */
	private static Integer windowBase(ActiveLayer layer) {
		return layer != null && layer.has(ChannelProtocol.Feature.STACK_WINDOW) ? layer.windowBaseInLevel() : null;
	}

	private static boolean sameLayer(ActiveLayer a, ActiveLayer b) {
		return a != null && b != null && a.level() == b.level() && a.is(b.stack(), b.layer());
	}
}
