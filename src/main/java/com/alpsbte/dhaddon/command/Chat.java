package com.alpsbte.dhaddon.command;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Building blocks for {@code /dhaddon} output, so every command looks the same. */
final class Chat {

	private static final String PREFIX = "[DH Addon] ";

	private Chat() {}

	static MutableComponent text(String text, ChatFormatting... style) {
		return Component.literal(text).withStyle(style);
	}

	/** Gold title with a grey subtitle. */
	static MutableComponent header(String title, String subtitle) {
		return text(title, ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(text(subtitle.isEmpty() ? "" : "  " + subtitle, ChatFormatting.GRAY));
	}

	/** One indented line: grey label, then the value. */
	static MutableComponent row(String label, Component value) {
		return text(" " + label + "  ", ChatFormatting.DARK_GRAY).append(value);
	}

	/** A coloured status dot followed by white text. */
	static MutableComponent dot(ChatFormatting colour, String text) {
		return text("● ", colour).append(text(text, ChatFormatting.WHITE));
	}

	/** Green tick or red cross. */
	static MutableComponent mark(boolean ok) {
		return ok ? text("✔", ChatFormatting.GREEN) : text("✘", ChatFormatting.RED);
	}

	static MutableComponent hover(MutableComponent component, String tooltip) {
		return component.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(text(tooltip, ChatFormatting.GRAY))));
	}

	/** Clickable {@code [label]} that runs {@code command}. */
	static MutableComponent button(String label, String command, String tooltip) {
		return hover(text("[" + label + "]", ChatFormatting.AQUA).withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(command))),
				tooltip + "\n" + command);
	}

	static void send(FabricClientCommandSource src, Component line) {
		src.sendFeedback(line);
	}

	static void ok(FabricClientCommandSource src, String text) {
		send(src, prefixed(text, ChatFormatting.GREEN));
	}

	static void error(FabricClientCommandSource src, String text) {
		src.sendError(prefixed(text, ChatFormatting.RED));
	}

	private static MutableComponent prefixed(String text, ChatFormatting colour) {
		return text(PREFIX, ChatFormatting.DARK_AQUA).append(text(text, colour));
	}
}
