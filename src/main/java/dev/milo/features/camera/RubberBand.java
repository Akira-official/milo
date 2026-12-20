package dev.milo.features.camera;

/**
 * Eases the camera across a server position correction instead of cutting to it. Contains no Minecraft types.
 *
 * <p>When the server moves the player back, the player is already at the new position; this only remembers the
 * jump and hands out a shrinking offset that the camera is drawn at. Several corrections in a row add up, starting
 * from wherever the camera is drawn at that moment, so the view never jumps.
 */
public final class RubberBand {
	private double startX;
	private double startY;
	private double startZ;
	private long start;
	private long duration;
	private boolean active;

	/** Offset of the last {@link #sample}, in blocks, to add to the camera position. */
	public double x;
	public double y;
	public double z;

	/**
	 * Records a correction.
	 *
	 * @param jumpX old position minus new position, likewise jumpY and jumpZ
	 * @param maxBlocks corrections longer than this are real teleports and are not eased; they also end any easing
	 * @return whether the correction will be eased
	 */
	public boolean correct(long now, double jumpX, double jumpY, double jumpZ, long durationNanos, double maxBlocks) {
		sample(now);
		double fromX = x + jumpX;
		double fromY = y + jumpY;
		double fromZ = z + jumpZ;
		double lengthSq = fromX * fromX + fromY * fromY + fromZ * fromZ;
		if (lengthSq > maxBlocks * maxBlocks || lengthSq < 1.0e-6 || durationNanos <= 0) {
			cancel();
			return false;
		}
		startX = fromX;
		startY = fromY;
		startZ = fromZ;
		start = now;
		duration = durationNanos;
		active = true;
		x = fromX;
		y = fromY;
		z = fromZ;
		return true;
	}

	/** Works out the offset at {@code now}. Returns whether there is any. */
	public boolean sample(long now) {
		if (!active) {
			x = y = z = 0.0;
			return false;
		}
		double t = (now - start) / (double) duration;
		if (t >= 1.0) {
			cancel();
			return false;
		}
		// Ease-out: moves fastest at first, so the view follows the correction promptly and settles gently.
		double remaining = Math.pow(1.0 - Math.max(t, 0.0), 3);
		x = startX * remaining;
		y = startY * remaining;
		z = startZ * remaining;
		return true;
	}

	public void cancel() {
		active = false;
		x = y = z = 0.0;
	}

	public boolean isActive() {
		return active;
	}
}
