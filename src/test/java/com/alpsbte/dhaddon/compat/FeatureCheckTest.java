package com.alpsbte.dhaddon.compat;

import com.alpsbte.dhaddon.net.ChannelProtocol.Feature;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeatureCheckTest {

	static SelfCheck.Result result(Feature feature, SelfCheck.Status status) {
		SelfCheck.Hook hook = new SelfCheck.Hook(feature, "Mixin", "Target", "method", List.of());
		return new SelfCheck.Result(hook, status, "");
	}

	static final SelfCheck.Result NO_OVERWRITE_OK = result(Feature.NO_OVERWRITE, SelfCheck.Status.OK);
	static final SelfCheck.Result WINDOW_OK = result(Feature.STACK_WINDOW, SelfCheck.Status.OK);

	@Test
	void everythingWorkingOffersEveryImplementedFeature() {
		int implemented = Feature.NO_OVERWRITE.mask() | Feature.CULLING.mask() | Feature.NEAR_LODS.mask() | Feature.STACK_WINDOW.mask();
		assertEquals(implemented, FeatureCheck.available(List.of(NO_OVERWRITE_OK, WINDOW_OK), true, true));
	}

	@Test
	void oneBrokenHookTurnsOffOnlyItsFeature() {
		List<SelfCheck.Result> results = List.of(NO_OVERWRITE_OK, result(Feature.STACK_WINDOW, SelfCheck.Status.SIGNATURE_CHANGED));
		int available = FeatureCheck.available(results, false, false);
		assertEquals(Feature.NO_OVERWRITE.mask(), available);
		String reason = FeatureCheck.unavailableReason(Feature.STACK_WINDOW, results, false, false);
		assertTrue(reason.contains(results.get(1).describe()), reason);
		assertNull(FeatureCheck.unavailableReason(Feature.NO_OVERWRITE, results, false, false));
	}

	@Test
	void nothingWithoutHooksOrDh() {
		assertEquals(0, FeatureCheck.available(List.of(), false, false));
		assertEquals(Feature.CULLING.mask() | Feature.NEAR_LODS.mask(), FeatureCheck.available(List.of(), true, true));
	}
}
