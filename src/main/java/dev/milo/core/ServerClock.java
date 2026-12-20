package dev.milo.core;

/**
 * Estimates the server's tick rate, arrival jitter and delivery stalls from time-update packets. These carry the
 * server's game time and are sent every 20 server ticks, so ticks elapsed divided by time elapsed is the real TPS.
 *
 * <p>Samples come from the network thread and are read on the client thread.
 */
public final class ServerClock {
	private static final int WINDOW = 4;
	private static final int STALL_CAPACITY = 16;
	private static final long STALL_MEMORY_NANOS = 60_000_000_000L;
	private static final double LATE_SECONDS = 0.25;
	private static final double CATCH_UP_SECONDS = 0.1;

	private final long[] gameTimes = new long[WINDOW + 1];
	private final long[] arrivals = new long[WINDOW + 1];
	private int count;
	private double targetTps = 20.0;
	private double jitterSeconds;
	private double lateness;
	private double lastSpacing;
	private double spacingBefore;
	private int spacings;
	private final long[] stalls = new long[STALL_CAPACITY];
	private int stallCount;

	public synchronized void reset() {
		count = 0;
		jitterSeconds = 0.0;
		lateness = 0.0;
		spacings = 0;
		stallCount = 0;
	}

	/** The rate the server intends to run at. Only differs from 20 after {@code /tick rate}. */
	public synchronized void setTargetTps(double target) {
		if (target > 0.0 && target != targetTps) {
			targetTps = target;
			count = 0;
		}
	}

	public synchronized void onTimeUpdate(long gameTime, long nanos) {
		if (count > 0) {
			long ticks = gameTime - gameTimes[count - 1];
			if (ticks == 0) {
				return; // an extra sync in the same tick, such as after /time set
			}
			if (ticks < 0 || ticks > 400) {
				count = 0; // a different world
				spacings = 0;
			} else if (count > 1) {
				measureIrregularity(ticks, (nanos - arrivals[count - 1]) / 1.0e9, nanos);
			}
		}
		if (count == gameTimes.length) {
			System.arraycopy(gameTimes, 1, gameTimes, 0, WINDOW);
			System.arraycopy(arrivals, 1, arrivals, 0, WINDOW);
			count--;
		}
		gameTimes[count] = gameTime;
		arrivals[count] = nanos;
		count++;
	}

	private void measureIrregularity(long ticks, double seconds, long nanos) {
		double deviation = seconds - ticks / windowTps();
		// Seconds per 20 ticks. An interval only counts as jitter once the next one shows it was not a lasting change
		// in tick rate: a rate change keeps the new spacing, while a late packet is followed by an early one.
		double spacing = seconds * 20.0 / ticks;
		if (spacings >= 2) {
			double irregular = Math.min(Math.abs(lastSpacing - spacingBefore), Math.abs(lastSpacing - spacing));
			jitterSeconds += (irregular * ticks / 20.0 - jitterSeconds) / 8.0;
		}
		spacingBefore = lastSpacing;
		lastSpacing = spacing;
		spacings++;
		// A server tick slowdown makes packets late and keeps them late. A network stall makes one late and the
		// next one early, because the data was already on its way.
		if (lateness > LATE_SECONDS && deviation < -CATCH_UP_SECONDS) {
			stalls[stallCount++ % STALL_CAPACITY] = nanos;
		}
		lateness = deviation;
	}

	public synchronized boolean hasTps() {
		return count >= 2;
	}

	/** Measured ticks per second, or the target rate while there is no measurement yet. */
	public synchronized double tps(long now) {
		if (count < 2) {
			return targetTps;
		}
		double measured = windowTps();
		// If the next update is overdue, the rate must already have dropped below the measured one.
		double waiting = (now - arrivals[count - 1]) / 1.0e9;
		if (waiting * measured > 24.0) {
			measured = 20.0 / waiting;
		}
		return Math.min(measured, targetTps);
	}

	private double windowTps() {
		double seconds = (arrivals[count - 1] - arrivals[0]) / 1.0e9;
		return seconds <= 0.0 ? targetTps : (gameTimes[count - 1] - gameTimes[0]) / seconds;
	}

	public synchronized double targetTps() {
		return targetTps;
	}

	public synchronized double jitterMs() {
		return jitterSeconds * 1000.0;
	}

	/** Stalls followed by a burst in the last minute. */
	public synchronized int recentStalls(long now) {
		int recent = 0;
		for (int i = 0; i < Math.min(stallCount, STALL_CAPACITY); i++) {
			if (now - stalls[i] < STALL_MEMORY_NANOS) {
				recent++;
			}
		}
		return recent;
	}
}
