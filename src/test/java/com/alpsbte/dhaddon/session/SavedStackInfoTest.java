package com.alpsbte.dhaddon.session;

import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.lang.reflect.Proxy;

import static com.alpsbte.dhaddon.Fixtures.EXTENDED_STACK_INFO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Stack info kept with the LODs, for levels without a server level key. */
class SavedStackInfoTest {

	@TempDir
	File folder;

	@Test
	void findsTheLayerByDimension() {
		SavedStackInfo.save(this.folder, EXTENDED_STACK_INFO);
		assertEquals(0, SavedStackInfo.load(this.folder, "minecraft:terra1").layer().offset());
		assertEquals(4032, SavedStackInfo.load(this.folder, "minecraft:terra2").layer().offset());
		assertNull(SavedStackInfo.load(this.folder, "minecraft:overworld"));
	}

	@Test
	void nothingWithoutAUsableFile() {
		assertNull(SavedStackInfo.load(null, "minecraft:terra2"));
		assertNull(SavedStackInfo.load(this.folder, "minecraft:terra2"));
		SavedStackInfo.save(this.folder, new byte[] {3, 0});
		assertNull(SavedStackInfo.load(this.folder, "minecraft:terra2"));
	}

	@Test
	void levelWithoutServerKeyUsesTheSavedLayerUntilReset() {
		StackSession.reset();
		SavedStackInfo.save(this.folder, EXTENDED_STACK_INFO);
		StackSession.onLevelLoad(level("minecraft:terra2"), this.folder);
		assertEquals(-4096, StackSession.active().windowBaseInLevel());

		// A StackInfo that arrives now must not replace the saved one (the stub has no save folder).
		StackSessionStateTest.connect();
		assertEquals(-4096, StackSession.active().windowBaseInLevel());

		// Into a dimension outside the stack: the Terra2 layer must not stay active.
		StackSession.onLevelLoad(level("minecraft:overworld"), this.folder);
		assertNull(StackSession.active());

		// Disconnect without an unload event from DH.
		StackSession.onLevelLoad(level("minecraft:terra2"), this.folder);
		StackSession.reset();
		assertNull(StackSession.active());
		assertFalse(StackSession.snapshot().levelLoaded());
	}

	/** A client level that only knows its dimension. */
	private static IClientLevelWrapper level(String dimension) {
		return (IClientLevelWrapper) Proxy.newProxyInstance(SavedStackInfoTest.class.getClassLoader(), new Class<?>[] {IClientLevelWrapper.class},
				(proxy, method, args) -> {
					if (method.getName().equals("getDimensionName")) {
						return dimension;
					}
					throw new UnsupportedOperationException(method.getName());
				});
	}
}
