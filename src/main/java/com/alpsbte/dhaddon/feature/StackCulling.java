package com.alpsbte.dhaddon.feature;

import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.alpsbte.dhaddon.session.StackSession;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.core.render.renderer.cullingFrustum.DhFrustumBounds;

/**
 * Culling override with the stack extent (protocol feature
 * {@code CULLING}). API only, no mixin.
 *
 * <p>DH culls each LOD section as a box from the level's minimum Y to minimum Y plus height
 * ({@code DH: render/RenderBufferHandler.java:170-187}). A combined stack LOD reaches beyond that
 * box, so a peak from a higher layer vanished when only its top was in view.
 *
 * <p>Where the server enabled {@code CULLING} for the loaded layer, the box spans the stack's
 * extent from {@code StackInfo}, translated into the level's own Y (protocol 5.2), joined with
 * DH's own box so it never culls more than DH would. With {@code STACK_WINDOW} it is the extent
 * clipped to the window ({@link #serverRange}).
 *
 * <p>For {@code /dhaddon debug}, every {@value #SAMPLE_EVERY}th pass is counted, including the
 * sections the extent keeps that DH's own box would have culled ("rescued"). That needs a second
 * frustum test, so it's not done on every frame. Bound permanently once DH is ready; without a
 * range it behaves exactly like DH's frustum. Only the main pass: the shadow pass of shader packs
 * ({@code IDhApiShadowCullingFrustum}) keeps DH's box.
 */
public final class StackCulling implements IDhApiCullingFrustum {

	/** Passes between two counted ones. */
	private static final int SAMPLE_EVERY = 20;

	/** A Y range in the level's own Y, top exclusive. */
	public record YRange(int min, int max) {
		@Override
		public String toString() {
			return "Y " + this.min + ".." + this.max;
		}
	}

	/**
	 * Counts of one sampled pass.
	 *
	 * @param overridden false if DH's own box was used
	 * @param box the box used
	 * @param dh DH's own box
	 */
	public record Pass(boolean overridden, YRange box, int tested, int culled, int rescued, YRange dh) {}

	private final DhFrustumBounds frustum = new DhFrustumBounds();
	private final DhFrustumBounds defaultFrustum = new DhFrustumBounds();

	private int passNumber;
	private boolean sampling;
	private boolean overridden;
	private YRange box;
	private YRange dh;
	private int tested;
	private int culled;
	private int rescued;

	/** The last sampled pass. Written on the render thread. */
	private volatile Pass lastPass;

	@Override
	public void update(int worldMinBlockY, int worldMaxBlockY, DhApiMat4f worldViewProjection) {
		if (this.sampling) {
			this.lastPass = new Pass(this.overridden, this.box, this.tested, this.culled, this.rescued, this.dh);
		}

		YRange range = activeRange(worldMinBlockY, worldMaxBlockY);
		this.overridden = range != null;
		this.box = this.overridden ? range : new YRange(worldMinBlockY, worldMaxBlockY);
		this.frustum.update(this.box.min(), this.box.max(), worldViewProjection);

		this.sampling = ++this.passNumber % SAMPLE_EVERY == 0;
		if (this.sampling) {
			this.dh = new YRange(worldMinBlockY, worldMaxBlockY);
			this.tested = 0;
			this.culled = 0;
			this.rescued = 0;
			if (this.overridden) {
				this.defaultFrustum.update(worldMinBlockY, worldMaxBlockY, worldViewProjection);
			}
		}
	}

	@Override
	public boolean intersects(int lodBlockPosMinX, int lodBlockPosMinZ, int lodBlockWidth, int lodDetailLevel) {
		boolean visible = this.frustum.intersects(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth, lodDetailLevel);
		if (this.sampling) {
			this.tested++;
			if (!visible) {
				this.culled++;
			} else if (this.overridden
					&& !this.defaultFrustum.intersects(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth, lodDetailLevel)) {
				this.rescued++;
			}
		}
		return visible;
	}

	/** The last sampled pass, or null before the first one. */
	public Pass lastPass() {
		return this.lastPass;
	}

	/** {@link #serverRange} for the loaded level; null outside a stack too. */
	public static YRange activeRange(int dhMinY, int dhMaxY) {
		StackSession.ActiveLayer layer = StackSession.active();
		return layer == null ? null : serverRange(layer.stack(), layer.layer(), dhMinY, dhMaxY);
	}

	/**
	 * The culling box the server's settings call for, or null for DH's own.
	 *
	 * <p>With {@code STACK_WINDOW}, DH's box starts at the window base but only spans the single
	 * world's height, which in Terra1 is half the window. All LOD data lies in the window, so the box
	 * is the stack extent clipped to it, whether or not {@code CULLING} is enabled. Otherwise, with
	 * {@code CULLING}, it is the extent joined with DH's box ({@link #extentInLevel}).
	 */
	static YRange serverRange(ChannelMessage.Stack stack, ChannelMessage.Layer layer, int dhMinY, int dhMaxY) {
		if (stack.has(ChannelProtocol.Feature.STACK_WINDOW)) {
			return windowInLevel(stack, layer);
		}
		return stack.has(ChannelProtocol.Feature.CULLING) ? extentInLevel(stack, layer, dhMinY, dhMaxY) : null;
	}

	/**
	 * The stack window in the level's own Y, {@code windowBase} up
	 * {@link ChannelMessage.Stack#usableWindowHeight()} blocks, clipped to the stack extent if the server sent a usable one that overlaps the window.
	 * An extent entirely outside the window leaves nothing to draw; the whole window is used then, so
	 * the box is still the window, not DH's single-world box.
	 */
	public static YRange windowInLevel(ChannelMessage.Stack stack, ChannelMessage.Layer layer) {
		int windowMin = layer.toLevelY(stack.windowBase());
		int windowMax = layer.toLevelY((long) stack.windowBase() + stack.usableWindowHeight());
		if (stack.extentMinY() <= stack.extentMaxY()) {
			int min = Math.max(windowMin, layer.toLevelY(stack.extentMinY()));
			int max = Math.min(windowMax, layer.toLevelY((long) stack.extentMaxY() + 1));
			if (min < max) {
				return new YRange(min, max);
			}
		}
		return new YRange(windowMin, windowMax);
	}

	/**
	 * The culling box for a level in a stack layer: the stack's extent in the level's own Y, joined
	 * with DH's box. The extent's top is inclusive, so the box ends one block above it, at the top
	 * face of that block.
	 *
	 * @return null if the server sent no usable extent (min above max)
	 */
	static YRange extentInLevel(ChannelMessage.Stack stack, ChannelMessage.Layer layer, int dhMinY, int dhMaxY) {
		if (stack.extentMinY() > stack.extentMaxY()) {
			return null;
		}
		return new YRange(
				Math.min(layer.toLevelY(stack.extentMinY()), dhMinY),
				Math.max(layer.toLevelY((long) stack.extentMaxY() + 1), dhMaxY));
	}
}
