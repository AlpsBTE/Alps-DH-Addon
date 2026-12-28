package com.alpsbte.dhaddon.feature;

import com.alpsbte.dhaddon.StackedHorizons;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import com.alpsbte.dhaddon.session.StackSession;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;

import java.util.Objects;

/**
 * Near LODs (protocol feature {@code NEAR_LODS}). API only, no mixin.
 *
 * <p>DH does not draw LODs closer than a clip distance derived from the vanilla render distance and
 * {@code overdrawPrevention} ({@code DH: RenderUtil.getNearClipPlaneInBlocks()}). The default -1 means up to
 * 90 % of the render distance. A low value lets the neighbouring layer's LODs render a few blocks
 * from the camera. DH clamps manual values to 0.05..1.0.
 *
 * <p>While the loaded level is a stack layer with {@code NEAR_LODS} enabled, the server's
 * {@code nearLods} value is set as an API override; it is cleared when the player leaves the stack
 * or the server. {@link #refresh()} recomputes this after every session change.
 *
 * <p>The override is an API value: it is not written to the player's config file and is gone after
 * a clear or a restart. In 3.4.0 the entry accepts API overrides ({@code ConfigEntry.Builder}
 * defaults {@code allowApiOverride} to true).
 */
public final class NearLods {

	/** DH's range for manual values ({@code DH: RenderUtil.getNearClipPlaneInBlocks()}). */
	private static final float MIN = 0.05f;
	private static final float MAX = 1.0f;

	private static final String API_USER = "Stacked Horizons";

	/** What {@link #refresh()} last set; null if nothing of ours is in effect. */
	private static Float applied;

	private NearLods() {}

	/** The overdraw value the server asks for in this layer, or null for DH's own. */
	static Float target(StackSession.ActiveLayer layer) {
		if (layer == null || !layer.has(ChannelProtocol.Feature.NEAR_LODS)) {
			return null;
		}
		float value = layer.stack().nearLods();
		// The plugin only sends 0.05..1.0 with the bit set. Anything else is ignored rather than
		// clamped, so a broken server can't push LODs into the player's face.
		return value >= MIN && value <= MAX ? value : null;
	}

	/**
	 * Sets or clears the API override to match the stack session. Called from the render thread
	 * (network handlers, DH init) and DH's level events, so it's synchronized. Clears only an
	 * override this addon set, never one of another mod. Does nothing until DH is initialised;
	 * {@link StackedHorizons} calls it again then.
	 */
	public static synchronized void refresh() {
		if (DhApi.Delayed.configs == null) {
			return;
		}
		Float next = target(StackSession.active());
		if (Objects.equals(next, applied)) {
			return;
		}

		IDhApiConfigValue<Float> entry = entry();
		if (next == null) {
			withdraw(entry);
			StackedHorizons.LOGGER.info("Near LODs off, overdraw prevention back to {}", entry.getValue());
		} else if (entry.setValue(next, API_USER)) {
			StackedHorizons.LOGGER.info("Near LODs on: overdraw prevention {}", next);
		} else {
			// Withdraw our previous value if there is one, and try again on the next refresh.
			withdraw(entry);
			applied = null;
			StackedHorizons.LOGGER.warn("DH refused the overdraw prevention override {}, using DH's own value; tried again on the next change", next);
			return;
		}
		applied = next;
	}

	/** Clears the API override only while it is still ours: another mod may have set its own since. */
	private static void withdraw(IDhApiConfigValue<Float> entry) {
		if (applied != null && applied.equals(entry.getApiValue())) {
			entry.clearValue();
		}
	}

	/** The value the last refresh applied, or null. */
	public static synchronized Float applied() {
		return applied;
	}

	/** DH's overdraw values and near clip, for {@code /dhaddon debug}. */
	public static String describeDh() {
		if (DhApi.Delayed.configs == null) {
			return "DH not initialised";
		}
		IDhApiConfigValue<Float> entry = entry();
		String near;
		try {
			near = String.format("%.1f", DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(0f));
		} catch (RuntimeException e) {
			near = "n/a (" + e.getClass().getSimpleName() + ")";
		}
		return "effective " + entry.getValue() + ", config " + entry.getTrueValue()
				+ ", API " + entry.getApiValue() + "; near clip " + near + " blocks";
	}

	private static IDhApiConfigValue<Float> entry() {
		return DhApi.Delayed.configs.graphics().overdrawPreventionRadius();
	}
}
