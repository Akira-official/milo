package dev.milo.features.instant;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Remembers what the server dropped for each kind of block break, so the next identical break can show its drop
 * at once. A drop is only predicted after the server dropped exactly the same thing the last two times, so random
 * drops (gravel, leaves, crops) are never guessed. Contains no Minecraft types.
 */
public final class DropMemory<K> {
	/** Marks a break that dropped nothing, or more than one item. */
	public static final Object NOTHING_TO_PREDICT = new Object();
	private static final int MAX_KEYS = 512;

	private final Map<K, Object[]> seen = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<K, Object[]> eldest) {
			return size() > MAX_KEYS;
		}
	};

	/** Records what one break of this kind dropped: one item description, or {@link #NOTHING_TO_PREDICT}. */
	public void observe(K key, Object drop) {
		Object[] last = seen.computeIfAbsent(key, k -> new Object[2]);
		last[0] = last[1];
		last[1] = drop;
	}

	/** The drop to show for this kind of break, or null when it is not known for sure. */
	public Object predict(K key) {
		Object[] last = seen.get(key);
		if (last == null || last[0] == null || last[1] == NOTHING_TO_PREDICT || !last[1].equals(last[0])) {
			return null;
		}
		return last[1];
	}

	public void clear() {
		seen.clear();
	}
}
