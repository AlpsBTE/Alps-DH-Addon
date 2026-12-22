package com.alpsbte.dhaddon.compat;

import com.seibel.distanthorizons.coreapi.ModInfo;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@code CameraZoomMixin} injects with {@code require = 0}, so a DH update that moves its targets would
 * bring the single-world zoom range back silently. It fails here instead.
 */
class CameraZoomTargetTest {

	@Test
	void updateReadsTheLevelRangeOnce() throws Exception {
		assumeFalse(ModInfo.VERSION.equals("3.4.0"), "DH only has the zoom range limit since 3.4.1");
		ClassNode node = new ClassNode();
		new ClassReader("com.seibel.distanthorizons.core.render.CameraZoom").accept(node, ClassReader.SKIP_DEBUG);
		List<String> calls = node.methods.stream().filter(m -> m.name.equals("update"))
				.flatMap(m -> Arrays.stream(m.instructions.toArray()))
				.filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast)
				.filter(call -> call.owner.endsWith("/IClientLevelWrapper"))
				.map(call -> call.name + call.desc)
				.toList();
		assertEquals(List.of("getMinHeight()I", "getMaxHeight()I"), calls);
	}
}
