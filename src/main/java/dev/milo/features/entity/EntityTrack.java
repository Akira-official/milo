package dev.milo.features.entity;

/**
 * Playback buffer for one entity's movement, measured in server ticks rather than client ticks.
 *
 * <p>Samples are stored on the server's timeline. A cursor follows them at the server's measured speed and is kept
 * a small buffer behind the newest sample, so slow ticks stretch the motion instead of freezing it and bunched-up
 * packets are evened out. Contains no Minecraft types, and allocates nothing after construction.
 */
public final class EntityTrack {
	private static final int CAPACITY = 32;
	private static final int MASK = CAPACITY - 1;
	/** Further behind than this and catching up gradually would be worse than skipping ahead. */
	private static final double MAX_LAG_TICKS = 10.0;
	private static final double ERROR_DECAY_SECONDS = 0.08;
	private static final double SNAP_DISTANCE_SQ = 8.0 * 8.0;

	/** Tick, x, y and z of each sample side by side, so one lookup touches one cache line. */
	private final double[] samples = new double[CAPACITY * 4];
	private int size;
	private int newest = -1;
	/** End of the segment the cursor was last found in, or -1. The cursor only moves forward between restarts. */
	private int segment = -1;

	private double cursor;
	private double speedFactor = 1.0;
	private long lastPacket;
	private long lastAdvance;
	/** Blocks per second. Sprinting is about 5.6, so a correction stays readable as motion. */
	private static final double MAX_CORRECTION_SPEED = 12.0;

	private double errorX;
	private double errorY;
	private double errorZ;

	/** Result of the last {@link #sample}. */
	public double x;
	public double y;
	public double z;
	private boolean early;
	private boolean late;
	/** Whether the last two movement steps had about the same direction and speed. */
	private boolean steady;
	private double gapErrorTicks = Double.NaN;

	public void reset() {
		size = 0;
		newest = -1;
		segment = -1;
		steady = false;
		errorX = errorY = errorZ = 0.0;
		speedFactor = 1.0;
	}

	public boolean isEmpty() {
		return size == 0;
	}

	/**
	 * Starts adding one movement packet. Follow with {@link #step} for each position, then {@link #endPacket}.
	 *
	 * @param packetTicks server ticks covered by the packet
	 */
	public void beginPacket(long now, double startX, double startY, double startZ, double packetTicks, double bufferTicks, double tps) {
		early = false;
		late = false;
		gapErrorTicks = Double.NaN;
		if (size > 0) {
			double gapTicks = (now - lastPacket) / 1.0e9 * tps;
			boolean idle = cursor >= samples[newest << 2] && gapTicks > packetTicks * 3.0 + bufferTicks;
			if (idle) {
				// The entity was standing still, so no packets were due. Build the buffer up again from where it is drawn.
				if (drawnRecently(now)) {
					restart(now, x, y, z, bufferTicks);
				} else {
					restart(now, samples[(newest << 2) + 1], samples[(newest << 2) + 2], samples[(newest << 2) + 3], bufferTicks);
				}
			} else {
				// Packets can be late simply because the entity paused. They are only early if delivery was uneven.
				early = gapTicks < packetTicks - 0.8;
				// Late while moving is what freezes vanilla's interpolation for a moment.
				boolean moving = lastSegmentMoved();
				late = gapTicks > packetTicks + 0.8 && moving;
				// Only while moving: a paused entity sends nothing, which says nothing about the network.
				if (moving) {
					gapErrorTicks = gapTicks - packetTicks;
				}
				double lagError = samples[newest << 2] - cursor - bufferTicks;
				speedFactor = 1.0 + Math.clamp(lagError * 0.25, -0.5, 1.0);
			}
		} else {
			restart(now, startX, startY, startZ, bufferTicks);
		}
		lastPacket = now;
	}

	/** Off-screen entities are not sampled, so their last drawn position means nothing. */
	private boolean drawnRecently(long now) {
		return now - lastAdvance < 250_000_000L;
	}

	private void restart(long now, double startX, double startY, double startZ, double bufferTicks) {
		reset();
		append(0.0, startX, startY, startZ);
		append(bufferTicks, startX, startY, startZ);
		cursor = 0.0;
		lastAdvance = now;
		x = startX;
		y = startY;
		z = startZ;
	}

	public void step(double tickOffset, double stepX, double stepY, double stepZ) {
		double dx = stepX - samples[(newest << 2) + 1];
		double dy = stepY - samples[(newest << 2) + 2];
		double dz = stepZ - samples[(newest << 2) + 3];
		if (dx * dx + dy * dy + dz * dz > SNAP_DISTANCE_SQ) {
			// A teleport. Gliding across the map would be a lie.
			restart(lastPacket, stepX, stepY, stepZ, 0.0);
			return;
		}
		append(samples[newest << 2] + Math.max(tickOffset, 1.0e-3), stepX, stepY, stepZ);
	}

	/** Keeps the drawn position continuous if the new data disagrees with what was extrapolated. */
	public void endPacket() {
		steady = measureSteady();
		if (!drawnRecently(lastPacket)) {
			errorX = errorY = errorZ = 0.0;
			return;
		}
		double shownX = x;
		double shownY = y;
		double shownZ = z;
		locate(0.0, 0.0);
		errorX = shownX - x;
		errorY = shownY - y;
		errorZ = shownZ - z;
		x = shownX;
		y = shownY;
		z = shownZ;
	}

	/**
	 * How much later (positive) or earlier (negative) than its server timing the last packet arrived, in server
	 * ticks. NaN when that cannot be judged, such as after a pause.
	 */
	public double gapErrorTicks() {
		return gapErrorTicks;
	}

	private static final double STEADY_SPAN_TICKS = 2.5;

	/** The newest sample at least {@code span} ticks older than sample {@code from}, or -1. */
	private int sampleBefore(int from, double span) {
		double limit = samples[from << 2] - span;
		int index = from;
		for (int i = 1; i < size; i++) {
			index = (index - 1) & MASK;
			if (samples[index << 2] <= limit) {
				return index;
			}
		}
		return -1;
	}

	public boolean isSteady() {
		return steady;
	}

	/**
	 * Compares the movement over the last few ticks with the few before: same direction within about 10 degrees, and
	 * speed within a quarter. Spans of several ticks reach back past the newest packet, so a turn between packets shows.
	 */
	private boolean measureSteady() {
		int c = newest;
		int b = sampleBefore(c, STEADY_SPAN_TICKS);
		int a = b < 0 ? -1 : sampleBefore(b, STEADY_SPAN_TICKS);
		if (a < 0) {
			return false;
		}
		double t1 = samples[b << 2] - samples[a << 2];
		double t2 = samples[c << 2] - samples[b << 2];
		if (t1 <= 1.0e-6 || t2 <= 1.0e-6) {
			return false;
		}
		double ax = (samples[(b << 2) + 1] - samples[(a << 2) + 1]) / t1;
		double ay = (samples[(b << 2) + 2] - samples[(a << 2) + 2]) / t1;
		double az = (samples[(b << 2) + 3] - samples[(a << 2) + 3]) / t1;
		double bx = (samples[(c << 2) + 1] - samples[(b << 2) + 1]) / t2;
		double by = (samples[(c << 2) + 2] - samples[(b << 2) + 2]) / t2;
		double bz = (samples[(c << 2) + 3] - samples[(b << 2) + 3]) / t2;
		double lengthA = Math.sqrt(ax * ax + ay * ay + az * az);
		double lengthB = Math.sqrt(bx * bx + by * by + bz * bz);
		if (lengthA < 0.02 || lengthB < 0.02) {
			return false; // standing, or barely moving: nothing to carry on
		}
		double ratio = lengthB / lengthA;
		double cos = (ax * bx + ay * by + az * bz) / (lengthA * lengthB);
		return ratio > 0.75 && ratio < 1.33 && cos > 0.985;
	}

	/** Whether the last packet arrived noticeably later than due while the entity was moving. */
	public boolean wasLate() {
		return late;
	}

	private boolean lastSegmentMoved() {
		if (size < 2) {
			return false;
		}
		int from = (newest - 1) & MASK;
		return Math.abs(samples[(newest << 2) + 1] - samples[(from << 2) + 1]) + Math.abs(samples[(newest << 2) + 2] - samples[(from << 2) + 2]) + Math.abs(samples[(newest << 2) + 3] - samples[(from << 2) + 3]) > 1.0e-4;
	}

	/** Whether the last packet arrived sooner than the server could have produced it. */
	public boolean wasEarly() {
		return early;
	}

	/** Advances playback to {@code now} and writes the position to {@link #x}, {@link #y} and {@link #z}. */
	public void sample(long now, double tps, double extrapolationTicks, double maxExtrapolation) {
		sample(now, tps, extrapolationTicks, maxExtrapolation, 0.0);
	}

	/**
	 * As {@link #sample(long, double, double, double)}, and an entity moving in a steady straight line may run on for
	 * up to {@code steadyTicks} past its last update, so a late packet does not stop it.
	 */
	public void sample(long now, double tps, double extrapolationTicks, double maxExtrapolation, double steadyTicks) {
		if (steady && steadyTicks > extrapolationTicks) {
			// Runs on at nearly full speed for the allowed time: the coasting curve is stretched to twice as long.
			sampleWith(now, tps, steadyTicks, steadyTicks * 2.0, maxExtrapolation);
		} else {
			sampleWith(now, tps, extrapolationTicks, extrapolationTicks, maxExtrapolation);
		}
	}

	private void sampleWith(long now, double tps, double ahead, double coast, double maxExtrapolation) {
		double extrapolationTicks = coast;
		double dt = Math.clamp((now - lastAdvance) / 1.0e9, 0.0, 1.0);
		lastAdvance = now;
		cursor += dt * tps * speedFactor;

		double end = samples[newest << 2];
		if (end - cursor > MAX_LAG_TICKS) {
			// Far behind after a burst: skip ahead, but fold the jump into the error so it eases out.
			locate(0.0, 0.0);
			double beforeX = x;
			double beforeY = y;
			double beforeZ = z;
			cursor = end - MAX_LAG_TICKS * 0.5;
			locate(0.0, 0.0);
			errorX += beforeX - x;
			errorY += beforeY - y;
			errorZ += beforeZ - z;
		}
		cursor = Math.min(cursor, end + ahead);
		locate(extrapolationTicks, maxExtrapolation);

		// Ease the error out, but never faster than an entity could plausibly move, so large corrections glide.
		double length = Math.sqrt(errorX * errorX + errorY * errorY + errorZ * errorZ);
		if (length > 0.0) {
			double removed = Math.min(length * decayFraction(dt), MAX_CORRECTION_SPEED * dt);
			double scale = (length - removed) / length;
			errorX *= scale;
			errorY *= scale;
			errorZ *= scale;
			if (length - removed < 1.0e-4) {
				errorX = errorY = errorZ = 0.0;
			}
		}
		x += errorX;
		y += errorY;
		z += errorZ;
	}

	/**
	 * True when the entity has played out its last movement and has nothing left to correct, so the drawn position
	 * is simply the last server position. Marks the track as drawn, as {@link #sample} would.
	 */
	public boolean settled(long now) {
		if (size == 0 || cursor < samples[newest << 2] || errorX != 0.0 || errorY != 0.0 || errorZ != 0.0 || lastSegmentMoved()) {
			return false;
		}
		lastAdvance = now;
		x = samples[(newest << 2) + 1];
		y = samples[(newest << 2) + 2];
		z = samples[(newest << 2) + 3];
		return true;
	}

	// Every entity is sampled with the same frame time, so the exponential is worked out once per frame.
	private static double cachedDt = -1.0;
	private static double cachedFraction;

	private static double decayFraction(double dt) {
		if (dt != cachedDt) {
			cachedDt = dt;
			cachedFraction = 1.0 - Math.exp(-dt / ERROR_DECAY_SECONDS);
		}
		return cachedFraction;
	}

	public boolean sampledSince(long nanos) {
		return lastAdvance > nanos;
	}

	/** Speed in blocks per server tick at the cursor, ignoring how fast those ticks are passing. */
	public double horizontalSpeedPerTick() {
		if (size < 2 || cursor >= samples[newest << 2]) {
			return 0.0;
		}
		int to = segmentEnd();
		int from = (to - 1) & MASK;
		double dx = samples[(to << 2) + 1] - samples[(from << 2) + 1];
		double dz = samples[(to << 2) + 3] - samples[(from << 2) + 3];
		return Math.sqrt(dx * dx + dz * dz) / (samples[to << 2] - samples[from << 2]);
	}

	private void locate(double extrapolationTicks, double maxExtrapolation) {
		double beyond = cursor - samples[newest << 2];
		if (beyond >= 0.0 || size < 2) {
			x = samples[(newest << 2) + 1];
			y = samples[(newest << 2) + 2];
			z = samples[(newest << 2) + 3];
			if (beyond > 0.0 && extrapolationTicks > 0.0 && size >= 2) {
				extrapolate(beyond, extrapolationTicks, maxExtrapolation);
			}
			return;
		}
		int to = segmentEnd();
		int from = (to - 1) & MASK;
		double t = Math.clamp((cursor - samples[from << 2]) / (samples[to << 2] - samples[from << 2]), 0.0, 1.0);
		x = samples[(from << 2) + 1] + (samples[(to << 2) + 1] - samples[(from << 2) + 1]) * t;
		y = samples[(from << 2) + 2] + (samples[(to << 2) + 2] - samples[(from << 2) + 2]) * t;
		z = samples[(from << 2) + 3] + (samples[(to << 2) + 3] - samples[(from << 2) + 3]) * t;
	}

	private void extrapolate(double beyond, double limit, double maxDistance) {
		int from = (newest - 1) & MASK;
		double span = samples[newest << 2] - samples[from << 2];
		// Coasts to a stop: full speed at first, none at the limit, covering half the distance of constant speed.
		double u = Math.min(beyond / limit, 1.0);
		double time = limit * (u - 0.5 * u * u) / span;
		double dx = (samples[(newest << 2) + 1] - samples[(from << 2) + 1]) * time;
		double dy = (samples[(newest << 2) + 2] - samples[(from << 2) + 2]) * time;
		double dz = (samples[(newest << 2) + 3] - samples[(from << 2) + 3]) * time;
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double scale = distance > maxDistance ? maxDistance / distance : 1.0;
		x += dx * scale;
		y += dy * scale;
		z += dz * scale;
	}

	/** Index of the first sample after the cursor. Usually the same segment as last frame, or the next one. */
	private int segmentEnd() {
		int index = segment;
		if (index < 0 || ((newest - index) & MASK) >= size - 1 || samples[((index - 1) & MASK) << 2] > cursor) {
			index = (newest - (size - 2)) & MASK; // the oldest segment end; start the walk from there
		}
		while (index != newest && samples[index << 2] <= cursor) {
			index = (index + 1) & MASK;
		}
		segment = index;
		return index;
	}

	private void append(double tick, double sx, double sy, double sz) {
		newest = (newest + 1) & MASK;
		samples[newest << 2] = tick;
		samples[(newest << 2) + 1] = sx;
		samples[(newest << 2) + 2] = sy;
		samples[(newest << 2) + 3] = sz;
		size = Math.min(size + 1, CAPACITY);
	}
}
