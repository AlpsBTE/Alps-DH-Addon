package com.alpsbte.dhaddon.compat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.net.JarURLConnection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import static java.util.Map.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Extended height layout audit: lists every DH method that takes
 * data point Y, ID or alpha apart with its own constants instead of DH's getters. Each one must be
 * overwritten by an extended height mixin or be known to be harmless. A DH update that adds one fails here,
 * instead of drawing wrong heights above 4095 in game.
 *
 * <p>A tripwire, not a proof: it finds the constants javac inlines from {@code FullDataPointUtil} and
 * {@code RenderDataPointUtil}, not arithmetic that computes them.
 */
class DataPointLayoutAuditTest {

	private static final Set<Long> LAYOUT_LONGS = Set.of(
			4095L, // Y masks
			0xFFFFFFL, // render MIN_MAX_Y_MASK, also COLOR_MASK
			0xFFF00L, ~0xFFF00L, // render MIN_Y_SHIFTED_MASK
			0xFFF00000L, ~0xFFF00000L, // render MAX_Y_SHIFTED_MASK
			0xFFFFFF00L, ~0xFFFFFF00L, // render VOID_SETTER
			0x7FFFFFFFL, ~0x7FFFFFFFL, // full ID_MASK, INVERSE_ID_MASK
			15L << 56, ~(15L << 56), // render alpha
			~(0xFFL << 48), ~(0xFFL << 32)); // render red and blue, whose lowest bits carry Y bit 12

	private static final Set<Integer> LAYOUT_INTS = Set.of(4095, 6095); // Y mask, MAX_WORLD_Y_SIZE

	private static final String OVERWRITTEN = "overwritten";

	/** Method ({@code class#name descriptor}, class relative to {@code com.seibel.distanthorizons}) to why it's fine. */
	private static final Map<String, String> KNOWN = Map.ofEntries(
			entry("core.util.FullDataPointUtil#encode(IIIBB)J", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#validateData(IIIBB)V", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#getId(J)I", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#getHeight(J)I", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#getBottomY(J)I", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#setId(JI)J", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#setHeight(JI)J", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#setBottomY(JI)J", OVERWRITTEN),
			entry("core.util.FullDataPointUtil#<clinit>()V", "computes the masks the overwritten methods no longer read"),
			entry("core.util.FullDataPointUtil#getSkyLight(J)I", "sky light keeps bits 56–59 in the full data point"),
			entry("core.util.FullDataPointUtil#setSkyLight(JI)J", "sky light keeps bits 56–59 in the full data point"),
			entry("core.util.RenderDataPointUtil#createDataPoint(IIIIIIIII)J", OVERWRITTEN),
			entry("core.util.RenderDataPointUtil#getYMax(J)S", OVERWRITTEN),
			entry("core.util.RenderDataPointUtil#getYMin(J)S", OVERWRITTEN),
			entry("core.util.RenderDataPointUtil#setYMin(JI)J", OVERWRITTEN),
			entry("core.util.RenderDataPointUtil#getAlpha(J)S", "alpha keeps DH's bits 56–59 in the render data point"),
			entry("core.util.RenderDataPointUtil#hasZeroHeight(J)Z", OVERWRITTEN),
			entry("core.util.RenderDataPointUtil#getColor(J)I", "reads the Y bits in red and blue as a colour change of 1/255"),
			entry("core.util.RenderDataPointReducingList#setMinY(II)V", OVERWRITTEN),
			entry("core.util.RenderDataPointReducingList#setMaxY(II)V", OVERWRITTEN),
			entry("core.util.RenderDataPointReducingList#setAlpha(II)V", "alpha keeps DH's bits 56–59 in the render data point"),
			entry("core.util.RenderDataPointReducingList#setRed(II)V", OVERWRITTEN),
			entry("core.util.RenderDataPointReducingList#setBlue(II)V", OVERWRITTEN),
			entry("core.util.RenderDataPointReducingList#reduceToOne(Lcom/seibel/distanthorizons/core/dataObjects/render/columnViews/ColumnRenderView;)J", OVERWRITTEN),
			entry("core.dataObjects.transformers.LodDataBuilder#validateOrThrowApiDataColumn(Ljava/util/List;)V",
					"caps data from DH's API (other mods) at 6095; server data never passes it"));

	@Test
	void everyMethodThatTakesDataPointsApartIsKnown() throws Exception {
		Set<String> found = new TreeSet<>();
		var connection = (JarURLConnection) ClassLoader.getSystemResource("com/seibel/distanthorizons/core/util/FullDataPointUtil.class").openConnection();
		connection.setUseCaches(false);
		try (JarFile jar = connection.getJarFile()) {
			for (JarEntry entry : Collections.list(jar.entries())) {
				String name = entry.getName();
				if (!name.startsWith("com/seibel/distanthorizons/") || !name.endsWith(".class")) {
					continue;
				}
				ClassNode node = new ClassNode();
				try (InputStream in = jar.getInputStream(entry)) {
					new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
				}
				for (MethodNode method : node.methods) {
					if (usesLayoutConstants(method)) {
						found.add(node.name.substring("com/seibel/distanthorizons/".length()).replace('/', '.') + "#" + method.name + method.desc);
					}
				}
			}
		}

		assertEquals(new TreeSet<>(KNOWN.keySet()), found,
				"DH methods that take data points apart changed. A new one needs an extended height overwrite (or a reason here); "
						+ "a missing one means DH moved code, so check the overwrites still cover it.");
	}

	private static boolean usesLayoutConstants(MethodNode method) {
		for (AbstractInsnNode insn : method.instructions) {
			if (insn instanceof LdcInsnNode ldc && (ldc.cst instanceof Long l && LAYOUT_LONGS.contains(l) || ldc.cst instanceof Integer i && LAYOUT_INTS.contains(i))) {
				return true;
			}
			if (insn instanceof IntInsnNode push && insn.getOpcode() == Opcodes.SIPUSH && LAYOUT_INTS.contains(push.operand)) {
				return true;
			}
			if (isLongShift(insn) && pushedInt(insn.getPrevious()) == 56) {
				return true; // render alpha (and the full data point's sky light)
			}
			if (insn instanceof FieldInsnNode field && field.owner.endsWith("/FullDataPointUtil")
					&& (field.name.equals("HEIGHT_MASK") || field.name.equals("MIN_Y_MASK"))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isLongShift(AbstractInsnNode insn) {
		int op = insn.getOpcode();
		return op == Opcodes.LSHL || op == Opcodes.LSHR || op == Opcodes.LUSHR;
	}

	private static int pushedInt(AbstractInsnNode insn) {
		return insn instanceof IntInsnNode push && insn.getOpcode() == Opcodes.BIPUSH ? push.operand : -1;
	}
}
