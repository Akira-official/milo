package dev.milo.hud;

/**
 * Decides when to tell the player that the lag they feel is the server's or the network's. Contains no Minecraft
 * types, so it can be tested on its own.
 *
 * <p>A slow server must stay slow for {@link #SHOW_AFTER_SECONDS} before the notice appears, and the notice stays
 * {@link #HIDE_AFTER_SECONDS} after it ends, so a single late packet never makes it flicker.
 */
public final class LagAlert {
	public enum State {
		NONE,
		/** The server is running clearly below its target tick rate. */
		SERVER_SLOW,
		/** Nothing at all has arrived from the server for longer than its tick rate explains. */
		STALLED
	}

	static final double SHOW_AFTER_SECONDS = 0.5;
	static final double HIDE_AFTER_SECONDS = 2.0;
	/** Below this share of the target rate the server counts as lagging. */
	static final double SLOW_SHARE = 0.75;
	/** Shortest silence that counts as a stall. */
	static final double MIN_STALL_SECONDS = 1.0;

	private State shown = State.NONE;
	private State pending = State.NONE;
	private double pendingSince;
	private double clearSince = Double.NaN;

	/**
	 * @param now seconds on any steady clock
	 * @param silentSeconds time since anything was last received from the server
	 * @param tps measured server tick rate, or NaN when not measured yet
	 * @param targetTps the rate the server is meant to run at
	 * @return the notice to show now
	 */
	public State update(double now, double silentSeconds, double tps, double targetTps) {
		State problem = detect(silentSeconds, tps, targetTps);
		if (problem != pending) {
			pending = problem;
			pendingSince = now;
		}
		if (problem == State.NONE) {
			if (shown != State.NONE) {
				if (Double.isNaN(clearSince)) {
					clearSince = now;
				}
				if (now - clearSince >= HIDE_AFTER_SECONDS) {
					shown = State.NONE;
					clearSince = Double.NaN;
				}
			}
			return shown;
		}
		clearSince = Double.NaN;
		// A stall is already a measured stretch of silence, so it shows at once; a slow rate must persist first.
		if (problem == State.STALLED || now - pendingSince >= SHOW_AFTER_SECONDS) {
			shown = problem;
		}
		return shown;
	}

	public static State detect(double silentSeconds, double tps, double targetTps) {
		boolean measured = Double.isFinite(tps) && tps > 0.0 && targetTps > 0.0;
		// A slow server sends its time updates less often (every 20 of its ticks), so silence is judged against that.
		double expectedGap = measured ? 20.0 / Math.min(tps, targetTps) : 1.0;
		if (silentSeconds > Math.max(MIN_STALL_SECONDS, expectedGap * 1.5)) {
			return State.STALLED;
		}
		if (measured && tps < targetTps * SLOW_SHARE) {
			return State.SERVER_SLOW;
		}
		return State.NONE;
	}

	public void reset() {
		shown = State.NONE;
		pending = State.NONE;
		clearSince = Double.NaN;
	}
}
