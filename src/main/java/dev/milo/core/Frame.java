package dev.milo.core;

/** Values shared by everything drawn in one frame, so each is measured once. Render thread only. */
public final class Frame {
	/** Below this share of the intended tick rate the server counts as slow. */
	private static final double SLOW = 0.925;

	private static long nanos = System.nanoTime();
	private static double tps = 20.0;
	private static boolean slow;
	private static double seconds;

	private Frame() {
	}

	public static void begin() {
		long now = System.nanoTime();
		seconds = Math.min((now - nanos) / 1.0e9, 0.25);
		nanos = now;
		tps = Milo.CONNECTION.clock.tps(now);
		slow = tps < Milo.CONNECTION.clock.targetTps() * SLOW;
	}

	public static long nanos() {
		return nanos;
	}

	/** Duration of the previous frame. */
	public static double seconds() {
		return seconds;
	}

	public static double tps() {
		return tps;
	}

	public static boolean serverIsSlow() {
		return slow;
	}
}
