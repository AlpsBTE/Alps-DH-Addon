package com.alpsbte.dhaddon.command;

import com.alpsbte.dhaddon.AlpsDhAddon;
import com.alpsbte.dhaddon.compat.FeatureCheck;
import com.alpsbte.dhaddon.compat.SelfCheck;
import com.alpsbte.dhaddon.feature.HookStats;
import com.alpsbte.dhaddon.feature.NearLods;
import com.alpsbte.dhaddon.feature.StackCulling;
import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.alpsbte.dhaddon.net.ChannelProtocol.Feature;
import com.alpsbte.dhaddon.session.AddonChannel;
import com.alpsbte.dhaddon.session.StackSession;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.seibel.distanthorizons.api.DhApi;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.stream.Collectors;

import static com.alpsbte.dhaddon.command.Chat.button;
import static com.alpsbte.dhaddon.command.Chat.dot;
import static com.alpsbte.dhaddon.command.Chat.header;
import static com.alpsbte.dhaddon.command.Chat.hover;
import static com.alpsbte.dhaddon.command.Chat.mark;
import static com.alpsbte.dhaddon.command.Chat.row;
import static com.alpsbte.dhaddon.command.Chat.send;
import static com.alpsbte.dhaddon.command.Chat.text;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * Client-side {@code /dhaddon}: status, the announced stacks, debug details, and two actions.
 * Exceptions thrown by a handler are logged and shown in chat by Fabric's command dispatcher.
 */
public final class AddonCommand {

	private static final String ROOT = "/dhaddon";

	private AddonCommand() {}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		Command<FabricClientCommandSource> status = ctx -> status(ctx.getSource());
		dispatcher.register(literal("dhaddon")
				.executes(status)
				.then(literal("status").executes(status))
				.then(literal("stacks").executes(ctx -> stacks(ctx.getSource())))
				.then(literal("debug").executes(ctx -> debug(ctx.getSource())))
				.then(literal("reconnect").executes(ctx -> reconnect(ctx.getSource())))
				.then(literal("rebuild").executes(ctx -> {
					Chat.ok(ctx.getSource(), AlpsDhAddon.clearRenderCache());
					return 1;
				})));
	}

	// --- /dhaddon ---

	private static int status(FabricClientCommandSource src) {
		StackSession.Snapshot session = StackSession.snapshot();
		send(src, header("Alps DH Addon", AddonChannel.addonVersion() + " · DH " + DhApi.getModVersion()));
		send(src, row("Server  ", server(session)));
		send(src, row("Level   ", level(session)));
		send(src, row("Features", features(session.active())));
		send(src, row("Hooks   ", hooks(SelfCheck.lastResults())));
		send(src, text(" ").append(button("Stacks", ROOT + " stacks", "Stacks announced by the server"))
				.append(" ").append(button("Debug", ROOT + " debug", "Hook counters, culling and overdraw details"))
				.append(" ").append(button("Rebuild", ROOT + " rebuild", "Rebuild DH's buffers from local data")));
		return 1;
	}

	private static MutableComponent server(StackSession.Snapshot session) {
		String range = ChannelProtocol.VERSION_RANGE;
		return switch (session.status()) {
			case NO_CHANNEL -> hover(dot(ChatFormatting.GRAY, "no addon channel"),
					"This server does not announce the DHSupport addon channel.");
			case HELLO_SENT -> dot(ChatFormatting.YELLOW, "waiting for the server");
			case CONNECTED -> hover(dot(ChatFormatting.GREEN, "connected · protocol " + session.welcome().protocol()),
					"Server implements: " + Feature.describe(session.welcome().features()));
			case INCOMPATIBLE -> hover(dot(ChatFormatting.RED, "incompatible"),
					(session.welcome().protocol() == ChannelProtocol.NO_PROTOCOL
							? "The server speaks none of protocol " + range
							: "The server chose protocol " + session.welcome().protocol() + ", this addon speaks " + range)
							+ ". Update the addon or the plugin.");
		};
	}

	private static MutableComponent level(StackSession.Snapshot session) {
		StackSession.ActiveLayer active = session.active();
		if (active == null) {
			return dot(ChatFormatting.GRAY, session.levelLoaded() ? "not a stack layer" : "none loaded");
		}
		return hover(dot(ChatFormatting.GREEN, active.layer().dimension() + " in stack " + active.stack().name()),
				"Level key " + active.layer().levelKey() + "\nOffset " + active.layer().offset());
	}

	private static MutableComponent features(StackSession.ActiveLayer active) {
		return ComponentUtils.formatList(FeatureCheck.IMPLEMENTED, Component.literal("  "), feature -> feature(feature, active));
	}

	/** Red if this client can't use it, green if it is on in this layer, grey otherwise. */
	private static MutableComponent feature(Feature feature, StackSession.ActiveLayer active) {
		String reason = AddonChannel.unavailableReason(feature);
		if (reason != null) {
			return hover(mark(false).append(text(" " + feature.displayName(), ChatFormatting.RED)), reason);
		}
		// The stack window always sets the culling box too (StackCulling.serverRange).
		boolean on = active != null && (active.has(feature) || feature == Feature.CULLING && active.has(Feature.STACK_WINDOW));
		if (!on) {
			return hover(text("– " + feature.displayName(), ChatFormatting.GRAY), "Not enabled by the server here.");
		}
		ChannelMessage.Stack stack = active.stack();
		String label = feature.displayName();
		String detail = switch (feature) {
			case NO_OVERWRITE -> "Chunk updates skipped: " + HookStats.CHUNK_UPDATES_SKIPPED.sum();
			case CULLING -> active.has(Feature.STACK_WINDOW)
					? "Box: the stack window, level " + StackCulling.windowInLevel(stack, active.layer())
					: "Box: the stack extent, stack Y " + stack.extentMinY() + ".." + stack.extentMaxY() + " (top inclusive)";
			case NEAR_LODS -> {
				Float applied = NearLods.applied();
				label += " " + stack.nearLods();
				yield applied == null ? "Not applied: invalid value or DH refused it" : "Overdraw prevention " + applied;
			}
			case EXTENDED_HEIGHT -> "Window stack Y " + window(stack);
			default -> "Stack Y " + stack.windowBase() + " = level Y " + active.windowBaseInLevel();
		};
		return hover(mark(true).append(text(" " + label, ChatFormatting.WHITE)), detail);
	}

	/** The window in stack Y, both ends inclusive, and its height. */
	private static String window(ChannelMessage.Stack stack) {
		return stack.windowBase() + ".." + ((long) stack.windowBase() + stack.usableWindowHeight() - 1) + " (" + stack.usableWindowHeight() + " blocks)";
	}

	private static MutableComponent hooks(List<SelfCheck.Result> results) {
		long ok = results.stream().filter(SelfCheck.Result::ok).count();
		boolean allOk = ok == results.size();
		String tooltip = results.stream().map(SelfCheck.Result::describe).collect(Collectors.joining("\n"));
		return hover(mark(allOk).append(text(" " + ok + "/" + results.size() + " ok", allOk ? ChatFormatting.WHITE : ChatFormatting.RED)), tooltip);
	}

	// --- /dhaddon stacks ---

	private static int stacks(FabricClientCommandSource src) {
		StackSession.Snapshot session = StackSession.snapshot();
		ChannelMessage.StackInfo info = session.stackInfo();
		send(src, header("Stacks", info == null ? "" : info.stacks().size() + " announced"));
		if (info == null) {
			send(src, row("", text(switch (session.status()) {
				case NO_CHANNEL -> "No addon channel on this server.";
				case HELLO_SENT -> "Waiting for the server to answer.";
				case CONNECTED -> "The server has not sent stack info yet.";
				case INCOMPATIBLE -> "Incompatible addon protocol, see /dhaddon.";
			}, ChatFormatting.GRAY)));
			return 1;
		}
		if (info.stacks().isEmpty()) {
			send(src, row("", text("The server has no stacks for this client.", ChatFormatting.GRAY)));
		}
		StackSession.ActiveLayer active = session.active();
		for (ChannelMessage.Stack stack : info.stacks()) {
			StringBuilder details = new StringBuilder("extent Y " + stack.extentMinY() + ".." + stack.extentMaxY());
			if (stack.has(Feature.STACK_WINDOW)) {
				details.append(" · window ").append(window(stack));
			}
			if (stack.has(Feature.NEAR_LODS)) {
				details.append(" · near LODs ").append(stack.nearLods());
			}
			send(src, text(" ■ ", ChatFormatting.GOLD).append(hover(text(stack.name(), ChatFormatting.WHITE, ChatFormatting.BOLD),
							"Enabled: " + Feature.describe(stack.features())))
					.append(text("  " + details, ChatFormatting.GRAY)));
			// Layers top to bottom, as they stack in the world.
			for (ChannelMessage.Layer layer : stack.layers().reversed()) {
				boolean here = active != null && active.is(stack, layer);
				send(src, text("    ", ChatFormatting.DARK_GRAY)
						.append(hover(text(layer.dimension(), here ? ChatFormatting.AQUA : ChatFormatting.WHITE), "Level key " + layer.levelKey()))
						.append(text("  offset " + layer.offset(), ChatFormatting.GRAY))
						.append(here ? text("  ◀ here", ChatFormatting.AQUA) : Component.empty()));
			}
		}
		return 1;
	}

	// --- /dhaddon debug ---

	private static int debug(FabricClientCommandSource src) {
		StackSession.Snapshot session = StackSession.snapshot();
		send(src, header("Debug", AlpsDhAddon.dhVersion()));
		for (SelfCheck.Result result : SelfCheck.lastResults()) {
			send(src, row("Hook     ", mark(result.ok()).append(text(" " + result.describe(), ChatFormatting.WHITE))));
		}
		send(src, row("Available", text(Feature.describe(AddonChannel.availableFeatures()), ChatFormatting.WHITE)));
		send(src, row("Hello    ", text(session.lastHello() == null ? "not sent"
				: "x" + session.helloCount() + ", offered " + Feature.describe(session.lastHello().features()), ChatFormatting.WHITE)));
		send(src, row("Counters ", text("chunk updates skipped " + HookStats.CHUNK_UPDATES_SKIPPED.sum()
				+ " · getMinHeight overrides " + HookStats.MIN_HEIGHT_OVERRIDDEN.sum()
				+ " · zoom range overrides " + HookStats.ZOOM_RANGE_OVERRIDDEN.sum()
				+ " · placeholder columns ignored " + HookStats.PLACEHOLDER_COLUMNS_IGNORED.sum(), ChatFormatting.WHITE)));
		send(src, row("Culling  ", text(describe(AlpsDhAddon.culling()), ChatFormatting.WHITE)));
		Float applied = NearLods.applied();
		send(src, row("Overdraw ", text("applied " + (applied == null ? "none" : applied) + "; " + NearLods.describeDh(), ChatFormatting.WHITE)));
		return 1;
	}

	private static String describe(StackCulling culling) {
		if (culling == null) {
			return "override not bound";
		}
		StackCulling.Pass pass = culling.lastPass();
		if (pass == null) {
			return "no pass yet";
		}
		return (pass.overridden() ? "stack box " + pass.box() : "DH default")
				+ " · tested " + pass.tested() + ", culled " + pass.culled()
				+ (pass.overridden() ? ", rescued " + pass.rescued() : "")
				+ " · DH box " + pass.dh();
	}

	// --- /dhaddon reconnect ---

	private static int reconnect(FabricClientCommandSource src) {
		if (!AddonChannel.sendHello("command")) {
			Chat.error(src, "No addon channel on this server (or not connected).");
			return 0;
		}
		Chat.ok(src, "Hello sent. " + ROOT + " shows the answer.");
		return 1;
	}
}
