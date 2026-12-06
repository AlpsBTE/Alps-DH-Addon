package com.alpsbte.dhaddon.compat;

import com.alpsbte.dhaddon.feature.ExtendedHeight;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.MixinService;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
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

	/** The DataPoint mixins and their DH targets: together they rewrite DH's data point layout. */
	private static final Map<String, String> DATA_POINT_TARGETS = Map.of(
			"FullDataPointUtilMixin", "com.seibel.distanthorizons.core.util.FullDataPointUtil",
			"RenderDataPointReducingListMixin", "com.seibel.distanthorizons.core.util.RenderDataPointReducingList",
			"RenderDataPointUtilMixin", "com.seibel.distanthorizons.core.util.RenderDataPointUtil");

	private static final Set<String> MEMBER_ANNOTATIONS = Set.of(Type.getDescriptor(Overwrite.class), Type.getDescriptor(Shadow.class));

	private String mixinPackage;
	private Boolean dataPointsMatch;

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		APPLIED.add(mixinInfo.getName());
	}

	@Override
	public void onLoad(String mixinPackage) {
		this.mixinPackage = mixinPackage;
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (!DATA_POINT_TARGETS.containsKey(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1))) {
			return true;
		}
		// All or none: one DataPoint mixin alone leaves DH's own code reading a half-rewritten layout.
		return ExtendedHeight.ENABLED && this.dataPointsMatch();
	}

	private synchronized boolean dataPointsMatch() {
		if (this.dataPointsMatch == null) {
			String missing = this.missingDataPointMember();
			if (missing != null) {
				LoggerFactory.getLogger("Alps DH Addon").error("Extended height disabled, DH's data point layout left unchanged: this DH version has no {}", missing);
			}
			this.dataPointsMatch = missing == null;
		}
		return this.dataPointsMatch;
	}

	/** The first DH method a DataPoint mixin overwrites or shadows that DH lacks, or null if all exist. */
	private String missingDataPointMember() {
		IClassBytecodeProvider bytecode = MixinService.getService().getBytecodeProvider();
		for (Map.Entry<String, String> entry : DATA_POINT_TARGETS.entrySet()) {
			ClassNode mixin, target;
			try {
				mixin = bytecode.getClassNode(this.mixinPackage + "." + entry.getKey());
				target = bytecode.getClassNode(entry.getValue());
			} catch (Exception e) {
				return entry.getValue() + " (" + e + ")";
			}
			for (MethodNode method : mixin.methods) {
				if (hasMemberAnnotation(method) && target.methods.stream().noneMatch(m -> m.name.equals(method.name) && m.desc.equals(method.desc))) {
					return entry.getValue() + "." + method.name + method.desc;
				}
			}
		}
		return null;
	}

	private static boolean hasMemberAnnotation(MethodNode method) {
		return Stream.of(method.visibleAnnotations, method.invisibleAnnotations)
				.filter(list -> list != null)
				.flatMap(List::stream)
				.map((AnnotationNode a) -> a.desc)
				.anyMatch(MEMBER_ANNOTATIONS::contains);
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
