package dev.milo.features.instant;

/**
 * The path a ghost (a client-only stand-in for something the server is about to spawn) has flown, one point per
 * client tick since it appeared. The real entity starts at the same place and follows the same physics, so at the
 * same age it should be at the same point. If it is not, the prediction was wrong and the real one is shown.
 * Contains no Minecraft types.
 */
public final class GhostPath {
	/** Ticks the real entity may run past the ghost's end before it is shown anyway. */
	static final int END_SLACK_TICKS = 3;
	private static final int CAPACITY = 400;

	public enum Verdict {
		/** The real entity is where the ghost was: keep showing the ghost. */
		KEEP,
		/** Show the real entity now. */
		RELEASE
	}

	private final double[] points = new double[CAPACITY * 3];
	private int size;
	private int endAge = -1;

	public void record(double x, double y, double z) {
		if (endAge >= 0) {
			return;
		}
		int index = Math.min(size, CAPACITY - 1);
		points[index * 3] = x;
		points[index * 3 + 1] = y;
		points[index * 3 + 2] = z;
		size = Math.min(size + 1, CAPACITY);
	}

	/** The ghost has hit something or come to rest; its path ends at the last recorded point. */
	public void end() {
		if (endAge < 0 && size > 0) {
			endAge = size - 1;
		}
	}

	public boolean ended() {
		return endAge >= 0;
	}

	public int size() {
		return size;
	}

	/** Distance from the ghost's point at {@code age} (the last point if the path is shorter) to (x, y, z). */
	public double deviation(int age, double x, double y, double z) {
		if (size == 0) {
			return Double.POSITIVE_INFINITY;
		}
		int index = Math.clamp(age, 0, size - 1);
		double dx = points[index * 3] - x;
		double dy = points[index * 3 + 1] - y;
		double dz = points[index * 3 + 2] - z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/**
	 * @param realAge client ticks since the real entity appeared
	 * @param resting whether the real entity has come to rest
	 * @param limit largest distance from the ghost's path still counted as the same flight
	 */
	public Verdict judge(int realAge, double x, double y, double z, boolean resting, double limit) {
		if (deviation(realAge, x, y, z) > limit) {
			return Verdict.RELEASE;
		}
		if (ended() && (resting || realAge >= endAge + END_SLACK_TICKS)) {
			return Verdict.RELEASE;
		}
		return Verdict.KEEP;
	}
}
