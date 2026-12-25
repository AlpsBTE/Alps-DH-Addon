package com.alpsbte.dhaddon.feature;

import java.util.concurrent.atomic.LongAdder;

/** Evidence that each mixin ran and acted, for {@code /dhaddon debug}. Written from DH's threads. */
public final class HookStats {

	public static final LongAdder CHUNK_UPDATES_SKIPPED = new LongAdder();
	public static final LongAdder MIN_HEIGHT_OVERRIDDEN = new LongAdder();
	public static final LongAdder ZOOM_RANGE_OVERRIDDEN = new LongAdder();
	public static final LongAdder PLACEHOLDER_COLUMNS_IGNORED = new LongAdder();

	private HookStats() {}
}
