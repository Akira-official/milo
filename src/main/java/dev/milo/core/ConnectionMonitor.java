package dev.milo.core;

import dev.milo.util.RollingAverage;

/** Real measurements about the current connection. Purely passive: nothing here ever sends a packet. */
public final class ConnectionMonitor {
	private static final long ACTION_DELAY_MEMORY_NANOS = 30_000_000_000L;

	public enum Quality { UNKNOWN, GOOD, FAIR, POOR }

	public final ServerClock clock = new ServerClock();
	private final RollingAverage ping = new RollingAverage(8);
	private final RollingAverage actionDelay = new RollingAverage(8);
	private long lastAction;
	private volatile long lastInbound = System.nanoTime();

	private final long[] sentSequences = new long[64];

	public void reset() {
		clock.reset();
		ping.clear();
		actionDelay.clear();
		java.util.Arrays.fill(sentSequences, 0L);
	}

	/** Network thread, for every packet received. */
	public void onInbound() {
		lastInbound = System.nanoTime();
	}

	public double secondsSinceInbound(long now) {
		return (now - lastInbound) / 1.0e9;
	}

	/** A latency reported by the server, or measured by vanilla's own F3 ping chart. */
	public void onPing(double millis) {
		if (millis > 0) {
			ping.add(millis);
		}
	}

	public void onSequenceSent(int sequence) {
		sentSequences[sequence & 63] = System.nanoTime();
	}

	public void onSequenceAck(int sequence) {
		long sent = sentSequences[sequence & 63];
		if (sent != 0L) {
			sentSequences[sequence & 63] = 0L;
			lastAction = System.nanoTime();
			actionDelay.add((lastAction - sent) / 1.0e6);
		}
	}

	public boolean hasPing() {
		return !ping.isEmpty();
	}

	public double pingMs() {
		return ping.get();
	}

	public boolean hasActionDelay(long now) {
		return !actionDelay.isEmpty() && now - lastAction < ACTION_DELAY_MEMORY_NANOS;
	}

	/** Time from sending a block action to the server confirming it. Includes the wait for the server's next tick. */
	public double actionDelayMs() {
		return actionDelay.get();
	}

	public Quality quality(long now) {
		if (!clock.hasTps()) {
			return Quality.UNKNOWN;
		}
		return grade(clock.tps(now) / clock.targetTps(), pingMs(), clock.jitterMs(), clock.recentStalls(now));
	}

	static Quality grade(double speed, double pingMs, double jitterMs, int stalls) {
		if (speed < 0.6 || pingMs > 250 || jitterMs > 100 || stalls >= 3) {
			return Quality.POOR;
		}
		if (speed < 0.9 || pingMs > 120 || jitterMs > 40 || stalls >= 1) {
			return Quality.FAIR;
		}
		return Quality.GOOD;
	}
}
