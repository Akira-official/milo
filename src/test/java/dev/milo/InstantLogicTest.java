package dev.milo;

import dev.milo.features.instant.DropMemory;
import dev.milo.features.instant.GhostPath;
import dev.milo.features.instant.GhostPath.Verdict;
import dev.milo.features.instant.SoundEchoes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstantLogicTest {
	private static final Object CLICK = new Object();
	private static final Object THUD = new Object();

	@Test
	void echoIsConsumedOnceNearbyAndInTime() {
		SoundEchoes echoes = new SoundEchoes();
		echoes.expect(CLICK, 10, 64, 10, 2.0, 1_000);
		assertFalse(echoes.consume(THUD, 10, 64, 10, 0), "different sound");
		assertFalse(echoes.consume(CLICK, 20, 64, 10, 0), "too far away");
		assertTrue(echoes.consume(CLICK, 10.5, 64, 10, 500));
		assertFalse(echoes.consume(CLICK, 10, 64, 10, 600), "only once");
	}

	@Test
	void lateEchoPlaysNormally() {
		SoundEchoes echoes = new SoundEchoes();
		echoes.expect(CLICK, 0, 0, 0, 2.0, 1_000);
		assertFalse(echoes.consume(CLICK, 0, 0, 0, 1_001));
		assertEquals(0, echoes.pending(1_001));
	}

	@Test
	void twoClicksNeedTwoEchoes() {
		SoundEchoes echoes = new SoundEchoes();
		echoes.expect(CLICK, 0, 0, 0, 2.0, 1_000);
		echoes.expect(CLICK, 0, 0, 0, 2.0, 1_000);
		assertTrue(echoes.consume(CLICK, 0, 0, 0, 0));
		assertTrue(echoes.consume(CLICK, 0, 0, 0, 0));
		assertFalse(echoes.consume(CLICK, 0, 0, 0, 0));
	}

	@Test
	void fullEchoListDropsTheOldest() {
		SoundEchoes echoes = new SoundEchoes();
		for (int i = 0; i < 20; i++) {
			echoes.expect(CLICK, 0, 0, 0, 2.0, 1_000 + i);
		}
		assertEquals(16, echoes.pending(0));
	}

	private static GhostPath arc(int ticks) {
		GhostPath path = new GhostPath();
		for (int t = 0; t < ticks; t++) {
			path.record(t * 1.5, 64 + t * 0.5 - t * t * 0.03, 0);
		}
		return path;
	}

	@Test
	void realFollowingTheGhostStaysHidden() {
		GhostPath path = arc(20);
		for (int age = 0; age < 15; age++) {
			assertEquals(Verdict.KEEP, path.judge(age, age * 1.5 + 0.1, 64 + age * 0.5 - age * age * 0.03, 0.1, false, 1.5));
		}
	}

	@Test
	void divergingRealIsShown() {
		GhostPath path = arc(20);
		assertEquals(Verdict.RELEASE, path.judge(5, 7.5, 70, 0, false, 1.5));
	}

	@Test
	void endedGhostHandsOverOnceTheRealCatchesUp() {
		GhostPath path = arc(10);
		path.end();
		assertTrue(path.ended());
		path.record(99, 99, 99); // nothing is recorded after the end
		assertEquals(10, path.size());
		double endY = 64 + 9 * 0.5 - 81 * 0.03;
		assertEquals(Verdict.KEEP, path.judge(10, 13.5, endY, 0, false, 1.5));
		assertEquals(Verdict.RELEASE, path.judge(9 + 3, 13.5, endY, 0, false, 1.5));
		assertEquals(Verdict.RELEASE, path.judge(9, 13.5, endY, 0, true, 1.5), "real came to rest");
	}

	@Test
	void emptyPathNeverMatches() {
		assertEquals(Verdict.RELEASE, new GhostPath().judge(0, 0, 0, 0, false, 1.5));
	}

	@Test
	void dropIsPredictedOnlyAfterTwoIdenticalBreaks() {
		DropMemory<String> memory = new DropMemory<>();
		assertNull(memory.predict("stone"));
		memory.observe("stone", "cobblestone x1");
		assertNull(memory.predict("stone"), "seen once");
		memory.observe("stone", "cobblestone x1");
		assertEquals("cobblestone x1", memory.predict("stone"));
	}

	@Test
	void randomDropsAreNeverGuessed() {
		DropMemory<String> memory = new DropMemory<>();
		memory.observe("gravel", "gravel x1");
		memory.observe("gravel", "flint x1");
		assertNull(memory.predict("gravel"));
		memory.observe("leaves", DropMemory.NOTHING_TO_PREDICT);
		memory.observe("leaves", DropMemory.NOTHING_TO_PREDICT);
		assertNull(memory.predict("leaves"));
	}

	@Test
	void aChangedDropStopsThePrediction() {
		DropMemory<String> memory = new DropMemory<>();
		memory.observe("ore", "raw iron x1");
		memory.observe("ore", "raw iron x1");
		memory.observe("ore", "raw iron x2");
		assertNull(memory.predict("ore"));
	}
}
