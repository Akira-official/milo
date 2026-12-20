package dev.milo.features.entity;

/**
 * How unevenly entity movement updates arrive, measured from the updates of moving entities themselves, and the
 * buffer that unevenness calls for. Contains no Minecraft types.
 *
 * <p>Each sample is how much later or earlier an update came than the server's own timing said it would. The
 * estimate rises quickly towards larger deviations and falls slowly towards smaller ones, so it settles near the
 * high end of the recent deviations (roughly their 90th percentile) rather than their mean. That is the amount a
 * buffer has to absorb, and one calm second does not shrink it just before the next burst.
 */
public final class ArrivalJitter {
	private static final double RISE = 1.0 / 8.0;
	private static final double FALL = 1.0 / 64.0;
	/** Deviations beyond this are stalls or pauses, not jitter. They are clipped so one stall cannot dominate. */
	private static final double CLIP_MS = 400.0;

	private double spreadMs;
	private int samples;

	public void reset() {
		spreadMs = 0.0;
		samples = 0;
	}

	/** @param deviationMs arrival time minus expected arrival time, in milliseconds; either sign */
	public void add(double deviationMs) {
		if (!Double.isFinite(deviationMs)) {
			return;
		}
		double deviation = Math.min(Math.abs(deviationMs), CLIP_MS);
		double rate = deviation > spreadMs ? RISE : FALL;
		spreadMs += (deviation - spreadMs) * rate;
		samples++;
	}

	public double spreadMs() {
		return spreadMs;
	}

	public boolean hasData() {
		return samples >= 8;
	}

	/**
	 * The buffer to use, between {@code minMs} and {@code maxMs}. Until there is enough data, the maximum, which is
	 * the safe choice.
	 */
	public double bufferMs(double minMs, double maxMs) {
		if (!hasData()) {
			return maxMs;
		}
		return Math.clamp(minMs + spreadMs, minMs, maxMs);
	}
}
