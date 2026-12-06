package com.alpsbte.dhaddon.compat;

import com.alpsbte.dhaddon.feature.ExtendedHeight;
import com.alpsbte.dhaddon.net.ChannelProtocol.Feature;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * Startup check per mixin target: does the method still exist with the signature this addon was
 * written against, and did Mixin apply the mixin class? Injectors use {@code require = 0}, so a
 * changed DH fails here instead of crashing the game, and {@link FeatureCheck} keeps the feature
 * out of {@code Hello}.
 *
 * <p>A passing check means the hook is in place. Whether it fires is shown by the counters in
 * {@code /dhaddon debug}.
 */
public final class SelfCheck {

	public enum Status { OK, TARGET_MISSING, SIGNATURE_CHANGED, NOT_APPLIED }

	public record Hook(Feature feature, String mixin, String targetClass, String method, List<String> params) {}

	public record Result(Hook hook, Status status, String detail) {
		public boolean ok() {
			return this.status == Status.OK;
		}

		public String describe() {
			return this.hook.feature().displayName() + " -> " + this.hook.targetClass() + "#" + this.hook.method() + ": " + this.status
					+ (ok() ? "" : " - " + this.detail);
		}
	}

	private static final String DH_CORE = "com.seibel.distanthorizons.core.";
	private static final String FULL = DH_CORE + "util.FullDataPointUtil";
	private static final String RENDER = DH_CORE + "util.RenderDataPointUtil";
	private static final String REDUCING = DH_CORE + "util.RenderDataPointReducingList";

	private static final List<Hook> HOOKS = List.of(
			new Hook(Feature.NO_OVERWRITE, "DhClientLevelMixin",
					DH_CORE + "level.DhClientLevel", "shouldProcessChunkUpdate",
					List.of(DH_CORE + "pos.DhChunkPos")),
			new Hook(Feature.STACK_WINDOW, "ClientLevelWrapperMixin",
					"com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper", "getMinHeight",
					List.of()),
			// One hook per data point layout mixin (protocol section 8). AddonMixinPlugin applies the three all or none,
			// after checking every method they overwrite or shadow against DH, so one method each shows whether they are in.
			extended("FullDataPointUtilMixin", FULL, "getHeight", "long"),
			extended("RenderDataPointUtilMixin", RENDER, "getYMax", "long"),
			extended("RenderDataPointReducingListMixin", REDUCING, "setMinY", "int", "int"));

	private static volatile List<Result> lastResults = List.of();

	private SelfCheck() {}

	public static List<Result> run() {
		ClassLoader loader = SelfCheck.class.getClassLoader();
		// Turned off, the extended height mixins are skipped on purpose; FeatureCheck reports why.
		lastResults = HOOKS.stream()
				.filter(hook -> hook.feature() != Feature.EXTENDED_HEIGHT || ExtendedHeight.ENABLED)
				.map(hook -> check(hook, loader))
				.toList();
		return lastResults;
	}

	public static List<Result> lastResults() {
		return lastResults;
	}

	private static Hook extended(String mixin, String targetClass, String method, String... params) {
		return new Hook(Feature.EXTENDED_HEIGHT, mixin, targetClass, method, List.of(params));
	}

	private static Result check(Hook hook, ClassLoader loader) {
		List<Method> candidates;
		try {
			// Loading without initialising is enough to make Mixin transform the class.
			Class<?> target = Class.forName(hook.targetClass(), false, loader);
			candidates = Arrays.stream(target.getDeclaredMethods())
					.filter(m -> m.getName().equals(hook.method()))
					.toList();
		} catch (ClassNotFoundException | LinkageError e) {
			return new Result(hook, Status.TARGET_MISSING, "cannot load " + hook.targetClass() + ": " + e);
		}

		if (candidates.isEmpty()) {
			return new Result(hook, Status.TARGET_MISSING, hook.method() + " not found");
		}
		boolean signatureMatches = candidates.stream()
				.anyMatch(m -> Arrays.stream(m.getParameterTypes()).map(Class::getName).toList().equals(hook.params()));
		if (!signatureMatches) {
			return new Result(hook, Status.SIGNATURE_CHANGED, hook.method() + " has a different signature");
		}

		return AddonMixinPlugin.APPLIED.contains(hook.mixin())
				? new Result(hook, Status.OK, "")
				: new Result(hook, Status.NOT_APPLIED, hook.mixin() + " was not applied");
	}
}
