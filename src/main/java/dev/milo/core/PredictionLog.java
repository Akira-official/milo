package dev.milo.core;

/** Counts predictions and rejections per feature. Printed to the log in debug mode. Client thread only. */
public final class PredictionLog {
	private static final int REPORT_INTERVAL_TICKS = 200;
	private static final Feature[] FEATURES = Feature.values();
	private static final int[] MADE = new int[FEATURES.length];
	private static final int[] REJECTED = new int[FEATURES.length];
	private static int ticks;
	private static boolean dirty;

	private PredictionLog() {
	}

	public static void made(Feature feature) {
		MADE[feature.ordinal()]++;
		dirty = true;
	}

	public static void rejected(Feature feature, String detail, Object subject) {
		REJECTED[feature.ordinal()]++;
		dirty = true;
		if (Milo.config().debug) {
			Milo.LOGGER.info("[debug] {} rejected: {} {}", feature, detail, subject);
		}
	}

	public static int madeCount(Feature feature) {
		return MADE[feature.ordinal()];
	}

	public static int rejectedCount(Feature feature) {
		return REJECTED[feature.ordinal()];
	}

	static void tick() {
		if (++ticks < REPORT_INTERVAL_TICKS) {
			return;
		}
		ticks = 0;
		if (!dirty || !Milo.config().debug) {
			return;
		}
		dirty = false;
		for (Feature feature : FEATURES) {
			int i = feature.ordinal();
			if (MADE[i] > 0 || REJECTED[i] > 0) {
				Milo.LOGGER.info("[debug] {}: {} made, {} rejected", feature, MADE[i], REJECTED[i]);
			}
		}
	}
}
