package com.alpsbte.dhaddon.compat;

import com.seibel.distanthorizons.coreapi.ModInfo;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * These mixins inject with {@code require = 0} and {@link SelfCheck} leaves them out, so a DH update that moves a
 * target would switch them off silently. It fails here instead.
 */
class MixinTargetTest {

	@Test
	void cameraZoomReadsTheLevelRangeOnce() throws IOException {
		assumeFalse(ModInfo.VERSION.equals("3.4.0"), "DH only has the zoom range limit since 3.4.1");
		assertEquals(List.of("getMinHeight()I", "getMaxHeight()I"),
				calls("render.CameraZoom", "update", "/IClientLevelWrapper"));
	}

	@Test
	void terrainCountReadsColumnsInOnePlace() throws IOException {
		assumeFalse(ModInfo.VERSION.startsWith("3.4."), "DH only waits for terrain since 3.5.0");
		assertEquals(List.of("getColumnAtRelPos(II)Lit/unimi/dsi/fastutil/longs/LongArrayList;"),
				calls("render.QuadTree.LodRenderSection", "countTerrainColumns", "/FullDataSourceV2"));
	}

	/** Every call the DH method makes on the owner, in order. */
	private static List<String> calls(String dhClass, String method, String owner) throws IOException {
		ClassNode node = new ClassNode();
		new ClassReader("com.seibel.distanthorizons.core." + dhClass).accept(node, ClassReader.SKIP_DEBUG);
		return node.methods.stream().filter(m -> m.name.equals(method))
				.flatMap(m -> Arrays.stream(m.instructions.toArray()))
				.filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast)
				.filter(call -> call.owner.endsWith(owner))
				.map(call -> call.name + call.desc)
				.toList();
	}
}
