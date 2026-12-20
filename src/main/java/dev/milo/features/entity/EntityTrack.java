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
	private static final double MAX_LAG_TICKS = 20.0;
	private static final double ERROR_DECAY_SECONDS = 0.08;
	private static final double SNAP_DISTANCE_SQ = 8.0 * 8.0;

	private final double[] ticks = new double[CAPACITY];
	private final double[] xs = new double[CAPACITY];
	private final double[] ys = new double[CAPACITY];
	private final double[] zs = new double[CAPACITY];
	private int size;
	private int newest = -1;

	private double cursor;
	private double speedFactor = 1.0;
	private long lastPacket;
	private long lastAdvance;
	private double errorX;
	private double errorY;
	private double errorZ;

	/** Result of the last {@link #sample}. */
	public double x;
	public double y;
	public double z;
	private boolean early;

	public void reset() {
		size = 0;
		newest = -1;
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
		if (size > 0) {
			double gapTicks = (now - lastPacket) / 1.0e9 * tps;
			boolean idle = cursor >= ticks[newest] && gapTicks > packetTicks * 3.0 + bufferTicks;
			if (idle) {
				// The entity was standing still, so no packets were due. Build the buffer up again from where it is drawn.
				if (drawnRecently(now)) {
					restart(now, x, y, z, bufferTicks);
				} else {
					restart(now, xs[newest], ys[newest], zs[newest], bufferTicks);
				}
			} else {
				// Packets can be late simply because the entity paused. They are only early if delivery was uneven.
				early = gapTicks < packetTicks - 0.8;
				double lagError = ticks[newest] - cursor - bufferTicks;
				speedFactor = 1.0 + Math.clamp(lagError * 0.25, -0.5, 0.5);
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
		double dx = stepX - xs[newest];
		double dy = stepY - ys[newest];
		double dz = stepZ - zs[newest];
		if (dx * dx + dy * dy + dz * dz > SNAP_DISTANCE_SQ) {
			// A teleport. Gliding across the map would be a lie.
			restart(lastPacket, stepX, stepY, stepZ, 0.0);
			return;
		}
		append(ticks[newest] + Math.max(tickOffset, 1.0e-3), stepX, stepY, stepZ);
	}

	/** Keeps the drawn position continuous if the new data disagrees with what was extrapolated. */
	public void endPacket() {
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

	/** Whether the last packet arrived sooner than the server could have produced it. */
	public boolean wasEarly() {
		return early;
	}

	/** Advances playback to {@code now} and writes the position to {@link #x}, {@link #y} and {@link #z}. */
	public void sample(long now, double tps, double extrapolationTicks, double maxExtrapolation) {
		double dt = Math.clamp((now - lastAdvance) / 1.0e9, 0.0, 1.0);
		lastAdvance = now;
		cursor += dt * tps * speedFactor;

		double end = ticks[newest];
		if (end - cursor > MAX_LAG_TICKS) {
			cursor = end - MAX_LAG_TICKS * 0.5;
		}
		cursor = Math.min(cursor, end + extrapolationTicks);
		locate(extrapolationTicks, maxExtrapolation);

		double decay = Math.exp(-dt / ERROR_DECAY_SECONDS);
		errorX *= decay;
		errorY *= decay;
		errorZ *= decay;
		x += errorX;
		y += errorY;
		z += errorZ;
	}

	/** Speed in blocks per server tick at the cursor, ignoring how fast those ticks are passing. */
	public double horizontalSpeedPerTick() {
		if (size < 2 || cursor >= ticks[newest]) {
			return 0.0;
		}
		int to = segmentEnd();
		int from = (to - 1) & MASK;
		return Math.hypot(xs[to] - xs[from], zs[to] - zs[from]) / (ticks[to] - ticks[from]);
	}

	private void locate(double extrapolationTicks, double maxExtrapolation) {
		double beyond = cursor - ticks[newest];
		if (beyond >= 0.0 || size < 2) {
			x = xs[newest];
			y = ys[newest];
			z = zs[newest];
			if (beyond > 0.0 && extrapolationTicks > 0.0 && size >= 2) {
				extrapolate(beyond, extrapolationTicks, maxExtrapolation);
			}
			return;
		}
		int to = segmentEnd();
		int from = (to - 1) & MASK;
		double t = Math.clamp((cursor - ticks[from]) / (ticks[to] - ticks[from]), 0.0, 1.0);
		x = xs[from] + (xs[to] - xs[from]) * t;
		y = ys[from] + (ys[to] - ys[from]) * t;
		z = zs[from] + (zs[to] - zs[from]) * t;
	}

	private void extrapolate(double beyond, double limit, double maxDistance) {
		int from = (newest - 1) & MASK;
		double span = ticks[newest] - ticks[from];
		// Coasts to a stop: full speed at first, none at the limit, covering half the distance of constant speed.
		double u = Math.min(beyond / limit, 1.0);
		double time = limit * (u - 0.5 * u * u) / span;
		double dx = (xs[newest] - xs[from]) * time;
		double dy = (ys[newest] - ys[from]) * time;
		double dz = (zs[newest] - zs[from]) * time;
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double scale = distance > maxDistance ? maxDistance / distance : 1.0;
		x += dx * scale;
		y += dy * scale;
		z += dz * scale;
	}

	/** Index of the first sample after the cursor. */
	private int segmentEnd() {
		int index = newest;
		for (int i = size - 1; i > 1; i--) {
			int previous = (index - 1) & MASK;
			if (ticks[previous] <= cursor) {
				break;
			}
			index = previous;
		}
		return index;
	}

	private void append(double tick, double sx, double sy, double sz) {
		newest = (newest + 1) & MASK;
		ticks[newest] = tick;
		xs[newest] = sx;
		ys[newest] = sy;
		zs[newest] = sz;
		size = Math.min(size + 1, CAPACITY);
	}
}
