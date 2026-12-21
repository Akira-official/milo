package dev.milo;

import dev.milo.features.entity.EntityTrack;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityTrackTest {
	private static final double SPEED = 0.2; // blocks per server tick
	private static final long FRAME = 1_000_000_000L / 120;
	private static final double BUFFER = 1.5;

	/** Plays a straight walk and returns {largest step per frame / expected step, share of frames with no movement}. */
	private static double[] walk(double tps, double jitterMs, long seed) {
		Random random = new Random(seed);
		EntityTrack track = new EntityTrack();
		int packets = 60;
		long[] arrivals = new long[packets];
		long previous = 0;
		for (int i = 0; i < packets; i++) {
			long ideal = (long) ((i + 1) * 3 / tps * 1e9);
			// TCP keeps order, so a late packet also holds back the ones behind it.
			previous = arrivals[i] = Math.max(previous, ideal + (long) (random.nextDouble() * jitterMs * 1e6));
		}
		double last = 0;
		double maxStep = 0;
		int frozen = 0;
		int frames = 0;
		int next = 0;
		long end = arrivals[packets - 1];
		for (long now = 0; now < end; now += FRAME) {
			while (next < packets && arrivals[next] <= now) {
				track.beginPacket(now, next * 3 * SPEED, 64, 0, 3, BUFFER, tps);
				for (int s = 1; s <= 3; s++) {
					track.step(1, (next * 3 + s) * SPEED, 64, 0);
				}
				track.endPacket();
				next++;
			}
			if (track.isEmpty()) {
				continue;
			}
			track.sample(now, tps, 0, 0);
			if (next > 8) {
				frames++;
				double step = track.x - last;
				assertTrue(step >= -1e-9, "moved backwards by " + step);
				maxStep = Math.max(maxStep, step);
				if (step < 1e-9) {
					frozen++;
				}
			}
			last = track.x;
		}
		double expected = SPEED * tps * FRAME / 1e9;
		return new double[] {maxStep / expected, frozen / (double) frames};
	}

	@Test
	void steadyServerPlaysAtConstantSpeed() {
		double[] result = walk(20, 0, 1);
		assertTrue(result[0] < 1.15, "peak speed " + result[0]);
		assertEquals(0.0, result[1], 1e-9);
	}

	@Test
	void halfSpeedServerStretchesInsteadOfFreezing() {
		double[] result = walk(10, 0, 1);
		assertTrue(result[0] < 1.15, "peak speed " + result[0]);
		assertEquals(0.0, result[1], 1e-9);
	}

	@Test
	void jitterIsAbsorbed() {
		for (int seed = 0; seed < 20; seed++) {
			double[] result = walk(20, 60, seed);
			assertTrue(result[0] < 1.6, "peak speed " + result[0]);
			assertTrue(result[1] < 0.02, "frozen share " + result[1]);
		}
	}

	private static EntityTrack moving(long[] clock) {
		EntityTrack track = new EntityTrack();
		for (int i = 0; i < 10; i++) {
			clock[0] += 150_000_000L;
			track.beginPacket(clock[0], i * 0.6, 64, 0, 3, BUFFER, 20);
			track.step(3, (i + 1) * 0.6, 64, 0);
			track.endPacket();
			track.sample(clock[0], 20, 0, 0);
		}
		return track;
	}

	@Test
	void extrapolationIsCapped() {
		long[] clock = {0};
		EntityTrack track = moving(clock);
		for (int i = 0; i < 400; i++) {
			clock[0] += FRAME;
			track.sample(clock[0], 20, 3, 0.1);
			assertTrue(track.x <= 6.0 + 0.1 + 1e-9, "overshot to " + track.x);
		}
		assertTrue(track.x > 6.0);
	}

	@Test
	void correctionAfterExtrapolationIsContinuous() {
		long[] clock = {0};
		EntityTrack track = moving(clock);
		for (int i = 0; i < 40; i++) {
			clock[0] += FRAME;
			track.sample(clock[0], 20, 3, 0.5);
		}
		double before = track.x;
		track.beginPacket(clock[0], 6.0, 64, 0, 3, BUFFER, 20);
		track.step(3, 6.0, 64, 0); // it had actually stopped
		track.endPacket();
		track.sample(clock[0], 20, 3, 0.5);
		assertEquals(before, track.x, 1e-6);
		for (int i = 0; i < 120; i++) {
			clock[0] += FRAME;
			track.sample(clock[0], 20, 0, 0);
		}
		assertEquals(6.0, track.x, 1e-3);
	}

	@Test
	void catchUpBurstStaysContinuous() {
		long[] clock = {0};
		EntityTrack track = moving(clock);
		double last = track.x;
		// 30 ticks of movement arrive at once, as when a server catches up after a stall.
		for (int i = 0; i < 10; i++) {
			track.beginPacket(clock[0], 6 + i * 0.6, 64, 0, 3, BUFFER, 20);
			track.step(3, 6 + (i + 1) * 0.6, 64, 0);
			track.endPacket();
		}
		for (int i = 0; i < 600; i++) {
			clock[0] += FRAME;
			track.sample(clock[0], 20, 0, 0);
			assertTrue(track.x - last < 0.25, "jumped " + (track.x - last));
			assertTrue(track.x >= last - 1e-9);
			last = track.x;
		}
		assertEquals(12.0, track.x, 1e-3);
	}

	@Test
	void teleportSnaps() {
		long[] clock = {0};
		EntityTrack track = moving(clock);
		track.beginPacket(clock[0], 6, 64, 0, 3, BUFFER, 20);
		track.step(3, 500, 64, 0);
		track.endPacket();
		track.sample(clock[0], 20, 0, 0);
		assertEquals(500, track.x, 1e-6);
	}

	private static final long TICK = 50_000_000L;

	/** Feeds packets of three ticks each, on time, along the given per-tick steps; returns the time of the last packet. */
	private static long feed(EntityTrack track, double[][] steps, int packets) {
		double x = 0;
		double z = 0;
		long now = 0;
		for (int p = 0; p < packets; p++) {
			now = p * 3 * TICK;
			track.beginPacket(now, x, 64, z, 3, BUFFER, 20.0);
			double[] step = steps[p % steps.length];
			for (int s = 1; s <= 3; s++) {
				x += step[0];
				z += step[1];
				track.step(1, x, 64, z);
			}
			track.endPacket();
			for (long t = now; t < now + 3 * TICK; t += FRAME) {
				track.sample(t, 20.0, 0.0, 0.5, 0.0);
			}
		}
		return now;
	}

	@Test
	void straightMoverRunsOnThroughALatePacket() {
		double[][] straight = {{SPEED, 0}};
		EntityTrack held = new EntityTrack();
		EntityTrack steady = new EntityTrack();
		long last = feed(held, straight, 8);
		feed(steady, straight, 8);
		assertTrue(steady.isSteady());
		double lastX = 8 * 3 * SPEED;
		// The next packet is 4 ticks late: sample well past the end of the data.
		long late = last + 3 * TICK + (long) (BUFFER * TICK) + 2 * TICK;
		for (long t = last + 3 * TICK; t <= late; t += FRAME) {
			held.sample(t, 20.0, 0.0, 0.5, 0.0);
			steady.sample(t, 20.0, 0.0, 0.5, 2.0);
		}
		assertEquals(lastX, held.x, 1e-9, "without steady prediction the entity stops at its last update");
		assertTrue(steady.x > lastX + SPEED, "a steady mover keeps going: " + steady.x);
		assertTrue(steady.x <= lastX + 2 * SPEED + 1e-9, "but never more than the allowed run-on: " + steady.x);
	}

	@Test
	void turningMoverDoesNotRunOn() {
		double[][] zigzag = {{SPEED, 0}, {0, SPEED}};
		EntityTrack track = new EntityTrack();
		long last = feed(track, zigzag, 8);
		org.junit.jupiter.api.Assertions.assertFalse(track.isSteady());
		double endX = 4 * 3 * SPEED;
		double endZ = 4 * 3 * SPEED;
		for (long t = last + 3 * TICK; t <= last + 10 * TICK; t += FRAME) {
			track.sample(t, 20.0, 0.0, 0.5, 2.0);
		}
		assertEquals(endX, track.x, 1e-9);
		assertEquals(endZ, track.z, 1e-9);
	}

	@Test
	void speedChangeIsNotSteady() {
		double[][] speeding = {{SPEED, 0}, {SPEED * 2, 0}};
		EntityTrack track = new EntityTrack();
		feed(track, speeding, 6);
		org.junit.jupiter.api.Assertions.assertFalse(track.isSteady());
	}

	@Test
	void standingStillIsNotSteady() {
		double[][] still = {{0, 0}};
		EntityTrack track = new EntityTrack();
		feed(track, still, 6);
		org.junit.jupiter.api.Assertions.assertFalse(track.isSteady());
	}
}
