package dev.milo.rig;

/** The scenario both sides follow, in seconds since the player joined. */
public enum Phase {
	SETTLE(0, 12, 20, 40, 0),
	STEADY(12, 27, 20, 40, 0),
	LOW_TPS(27, 52, 10, 40, 0),
	RECOVER(52, 60, 20, 40, 0),
	JITTER(60, 80, 20, 40, 120),
	ACTIONS(80, 100, 20, 100, 0);

	public final double start;
	public final double end;
	public final int tps;
	/** Added to each direction, so the round trip is twice this. */
	public final int delayMs;
	public final int jitterMs;

	Phase(double start, double end, int tps, int delayMs, int jitterMs) {
		this.start = start;
		this.end = end;
		this.tps = tps;
		this.delayMs = delayMs;
		this.jitterMs = jitterMs;
	}

	public static Phase at(double seconds) {
		for (Phase phase : values()) {
			if (seconds < phase.end) {
				return phase;
			}
		}
		return ACTIONS;
	}
}
