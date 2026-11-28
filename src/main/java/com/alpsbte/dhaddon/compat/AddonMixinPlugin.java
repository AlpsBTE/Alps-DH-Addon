package com.alpsbte.dhaddon.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records which mixins Mixin actually applied, for the self-check. Lives outside the mixin
 * package because classes in that package must not be referenced from mod code.
 *
 * <p>{@code Mixins.getMixinsForClass(target)} cannot replace this: Mixin 0.8.7 records applied
 * mixins on the mixin's own {@code ClassInfo}, not the target's ({@code MixinInfo.postApply}), so
 * it returns an empty set for a target class.
 */
public final class AddonMixinPlugin implements IMixinConfigPlugin {

	/** Simple names of applied mixin classes, e.g. {@code DhClientLevelMixin}. */
	static final Set<String> APPLIED = ConcurrentHashMap.newKeySet();

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		APPLIED.add(mixinInfo.getName());
	}

	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
