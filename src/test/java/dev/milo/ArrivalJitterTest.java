package dev.milo;

import dev.milo.features.entity.ArrivalJitter;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArrivalJitterTest {
	@Test
	void usesTheMaximumUntilItHasSeenEnough() {
		ArrivalJitter jitter = new ArrivalJitter();
		assertEquals(100.0, jitter.bufferMs(50, 100));
		for (int i = 0; i < 7; i++) {
			jitter.add(0.0);
		}
		assertEquals(100.0, jitter.bufferMs(50, 100));
		jitter.add(0.0);
		assertEquals(50.0, jitter.bufferMs(50, 100));
	}

	@Test
	void steadyConnectionGetsTheSmallestBuffer() {
		ArrivalJitter jitter = new ArrivalJitter();
		Random random = new Random(1);
		for (int i = 0; i < 500; i++) {
			jitter.add(random.nextGaussian() * 3.0);
		}
		double buffer = jitter.bufferMs(50, 100);
		assertTrue(buffer >= 50.0 && buffer < 60.0, "buffer " + buffer);
	}

	@Test
	void shakyConnectionGetsTheLargestBuffer() {
		ArrivalJitter jitter = new ArrivalJitter();
		Random random = new Random(2);
		for (int i = 0; i < 500; i++) {
			jitter.add(random.nextDouble() * 120.0 - 60.0);
		}
		double buffer = jitter.bufferMs(50, 100);
		assertTrue(buffer > 85.0, "buffer " + buffer);
	}

	@Test
	void risesFastAndFallsSlowly() {
		ArrivalJitter jitter = new ArrivalJitter();
		for (int i = 0; i < 100; i++) {
			jitter.add(0.0);
		}
		for (int i = 0; i < 16; i++) {
			jitter.add(40.0);
		}
		double afterBurst = jitter.spreadMs();
		assertTrue(afterBurst > 30.0, "rose to " + afterBurst);
		for (int i = 0; i < 16; i++) {
			jitter.add(0.0);
		}
		assertTrue(jitter.spreadMs() > afterBurst * 0.7, "fell to " + jitter.spreadMs());
	}

	@Test
	void oneStallCannotBlowItUp() {
		ArrivalJitter jitter = new ArrivalJitter();
		for (int i = 0; i < 100; i++) {
			jitter.add(2.0);
		}
		jitter.add(5_000.0);
		assertTrue(jitter.spreadMs() < 60.0, "jumped to " + jitter.spreadMs());
	}

	@Test
	void ignoresGarbageAndResets() {
		ArrivalJitter jitter = new ArrivalJitter();
		jitter.add(Double.NaN);
		jitter.add(Double.POSITIVE_INFINITY);
		assertEquals(0.0, jitter.spreadMs());
		for (int i = 0; i < 20; i++) {
			jitter.add(80.0);
		}
		jitter.reset();
		assertEquals(0.0, jitter.spreadMs());
		assertEquals(100.0, jitter.bufferMs(50, 100));
	}
}
