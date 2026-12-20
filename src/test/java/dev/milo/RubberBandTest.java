package dev.milo;

import dev.milo.features.camera.RubberBand;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RubberBandTest {
	private static final long MS = 1_000_000L;
	private static final long DURATION = 120 * MS;

	@Test
	void startsAtTheOldPositionAndEndsAtTheNewOne() {
		RubberBand band = new RubberBand();
		assertTrue(band.correct(0, 1.5, 0, -0.5, DURATION, 4.0));
		assertTrue(band.sample(0));
		assertEquals(1.5, band.x, 1e-9);
		assertEquals(-0.5, band.z, 1e-9);
		assertTrue(band.sample(DURATION / 2));
		assertTrue(band.x > 0 && band.x < 1.5);
		assertFalse(band.sample(DURATION));
		assertEquals(0.0, band.x);
		assertFalse(band.isActive());
	}

	@Test
	void shrinksSteadilyWithoutOvershooting() {
		RubberBand band = new RubberBand();
		band.correct(0, 2.0, 0, 0, DURATION, 4.0);
		double last = 2.0;
		for (long t = 0; t <= DURATION; t += MS) {
			band.sample(t);
			assertTrue(band.x <= last + 1e-12, "grew at " + t);
			assertTrue(band.x >= 0.0, "overshot at " + t);
			last = band.x;
		}
	}

	@Test
	void secondCorrectionContinuesFromTheDrawnPosition() {
		RubberBand band = new RubberBand();
		band.correct(0, 1.0, 0, 0, DURATION, 4.0);
		band.sample(30 * MS);
		double drawn = band.x;
		// Pulled back again by 0.5 while still easing: the view must not jump.
		band.correct(30 * MS, 0.5, 0, 0, DURATION, 4.0);
		band.sample(30 * MS);
		assertEquals(drawn + 0.5, band.x, 1e-9);
	}

	@Test
	void realTeleportsAreNotEased() {
		RubberBand band = new RubberBand();
		assertFalse(band.correct(0, 50.0, 0, 0, DURATION, 4.0));
		assertFalse(band.sample(MS));
		assertEquals(0.0, band.x);
	}

	@Test
	void aTeleportEndsEasingInProgress() {
		RubberBand band = new RubberBand();
		band.correct(0, 1.0, 0, 0, DURATION, 4.0);
		assertFalse(band.correct(10 * MS, 0, 100.0, 0, DURATION, 4.0));
		assertFalse(band.sample(11 * MS));
		assertEquals(0.0, band.x);
		assertEquals(0.0, band.y);
	}

	@Test
	void tinyAndZeroLengthCorrectionsAreIgnored() {
		RubberBand band = new RubberBand();
		assertFalse(band.correct(0, 0, 0, 0, DURATION, 4.0));
		assertFalse(band.correct(0, 0.0001, 0, 0, DURATION, 4.0));
		assertFalse(band.correct(0, 1.0, 0, 0, 0, 4.0));
	}
}
