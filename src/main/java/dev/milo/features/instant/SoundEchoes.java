package dev.milo.features.instant;

/**
 * Sounds played early on the client, waiting for the server's copy so it can be skipped. Every expected sound is
 * consumed at most once; anything not matched in time is forgotten and the server's sound then plays as usual.
 * Contains no Minecraft types: the sound is any object compared by identity.
 */
public final class SoundEchoes {
	private static final int CAPACITY = 16;

	private final Object[] sounds = new Object[CAPACITY];
	private final double[] positions = new double[CAPACITY * 3];
	private final double[] radiusSq = new double[CAPACITY];
	private final long[] deadlines = new long[CAPACITY];

	/** Remembers a sound played at (x, y, z) whose server copy should arrive within {@code untilNanos}. */
	public void expect(Object sound, double x, double y, double z, double radius, long untilNanos) {
		int slot = 0;
		long oldest = Long.MAX_VALUE;
		for (int i = 0; i < CAPACITY; i++) {
			if (sounds[i] == null) {
				slot = i;
				break;
			}
			if (deadlines[i] < oldest) {
				oldest = deadlines[i];
				slot = i;
			}
		}
		sounds[slot] = sound;
		positions[slot * 3] = x;
		positions[slot * 3 + 1] = y;
		positions[slot * 3 + 2] = z;
		radiusSq[slot] = radius * radius;
		deadlines[slot] = untilNanos;
	}

	/** True, and forgets the match, if this sound from the server was already played locally. */
	public boolean consume(Object sound, double x, double y, double z, long now) {
		for (int i = 0; i < CAPACITY; i++) {
			if (sounds[i] == null) {
				continue;
			}
			if (now > deadlines[i]) {
				sounds[i] = null;
				continue;
			}
			if (sounds[i] != sound) {
				continue;
			}
			double dx = positions[i * 3] - x;
			double dy = positions[i * 3 + 1] - y;
			double dz = positions[i * 3 + 2] - z;
			if (dx * dx + dy * dy + dz * dz <= radiusSq[i]) {
				sounds[i] = null;
				return true;
			}
		}
		return false;
	}

	public int pending(long now) {
		int count = 0;
		for (int i = 0; i < CAPACITY; i++) {
			if (sounds[i] != null && now <= deadlines[i]) {
				count++;
			}
		}
		return count;
	}

	public void clear() {
		java.util.Arrays.fill(sounds, null);
	}
}
