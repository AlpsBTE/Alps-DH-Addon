package com.alpsbte.dhaddon.compat;

import com.alpsbte.dhaddon.feature.ExtendedHeight;
import com.alpsbte.dhaddon.net.ChannelProtocol.Feature;

import java.util.List;

/**
 * Turns the startup self-check into the feature bits offered in {@code Hello} (protocol section
 * 6). A feature is offered only if this build implements it and everything it needs works, so a DH
 * update that breaks one mixin switches off that one feature on both sides. The server enables
 * {@code STACK_WINDOW} only together with {@code NO_OVERWRITE}, and {@code EXTENDED_HEIGHT} only together
 * with {@code STACK_WINDOW} (protocol section 6), so {@code EXTENDED_HEIGHT} needs the window's hook too.
 */
public final class FeatureCheck {

	/** Features this addon build implements, in protocol order. */
	public static final List<Feature> IMPLEMENTED = List.of(Feature.NO_OVERWRITE, Feature.CULLING, Feature.NEAR_LODS, Feature.STACK_WINDOW,
			Feature.EXTENDED_HEIGHT);

	private FeatureCheck() {}

	/**
	 * Features this client can use now.
	 *
	 * @param cullingBound is the culling override bound? (DH API, after DH init)
	 * @param configApiReady can DH config values be overridden through the API?
	 */
	public static int available(List<SelfCheck.Result> results, boolean cullingBound, boolean configApiReady) {
		int features = 0;
		for (Feature feature : IMPLEMENTED) {
			if (unavailableReason(feature, results, cullingBound, configApiReady) == null) {
				features |= feature.mask();
			}
		}
		return features;
	}

	/** Why this client can't use the feature, or null if it can. */
	public static String unavailableReason(Feature feature, List<SelfCheck.Result> results, boolean cullingBound, boolean configApiReady) {
		return switch (feature) {
			case CULLING -> cullingBound ? null : "The culling override is not bound (DH not ready, or binding failed; see the log).";
			case NEAR_LODS -> configApiReady ? null : "DH's config API is not ready.";
			case NO_OVERWRITE, STACK_WINDOW -> hookProblem(feature, results);
			case EXTENDED_HEIGHT -> {
				if (!ExtendedHeight.ENABLED) {
					yield "Turned off with -Dstackedhorizons.extendedHeight=false.";
				}
				String problem = hookProblem(feature, results);
				if (problem == null && hookProblem(Feature.STACK_WINDOW, results) != null) {
					problem = "Needs the stack window, whose hook failed.";
				}
				yield problem;
			}
		};
	}

	/** Null if the feature has at least one hook and all of them passed. */
	private static String hookProblem(Feature feature, List<SelfCheck.Result> results) {
		List<SelfCheck.Result> hooks = results.stream().filter(r -> r.hook().feature() == feature).toList();
		if (hooks.isEmpty()) {
			return "No hook check ran for this feature.";
		}
		List<String> failed = hooks.stream().filter(r -> !r.ok()).map(SelfCheck.Result::describe).toList();
		return failed.isEmpty() ? null : "Hook failed, not offered to the server:\n" + String.join("\n", failed);
	}
}
