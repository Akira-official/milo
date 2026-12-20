package dev.milo;

import dev.milo.config.MiloConfig;
import dev.milo.core.ServerClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerClockTest {
	private static long seconds(double s) {
		return (long) (s * 1e9);
	}

	@Test
	void measuresHalfSpeed() {
		ServerClock clock = new ServerClock();
		assertFalse(clock.hasTps());
		for (int i = 0; i < 10; i++) {
			clock.onTimeUpdate(1000 + i * 20L, seconds(i * 2.0));
		}
		assertEquals(10.0, clock.tps(seconds(18.5)), 0.01);
		assertEquals(0, clock.recentStalls(seconds(18.5)));
		assertEquals(0.0, clock.jitterMs(), 0.01);
	}

	@Test
	void tickRateChangeIsNotJitter() {
		ServerClock clock = new ServerClock();
		for (int i = 0; i < 6; i++) {
			clock.onTimeUpdate(i * 20L, seconds(i));
		}
		for (int i = 1; i <= 6; i++) {
			clock.onTimeUpdate(100 + i * 20L, seconds(5 + i * 2.0));
		}
		assertTrue(clock.jitterMs() < 150, "jitter " + clock.jitterMs());
		for (int i = 7; i <= 20; i++) {
			clock.onTimeUpdate(100 + i * 20L, seconds(5 + i * 2.0));
		}
		assertTrue(clock.jitterMs() < 15, "jitter " + clock.jitterMs());
		assertEquals(10.0, clock.tps(seconds(45.5)), 0.01);
	}

	@Test
	void overdueUpdateLowersTheEstimate() {
		ServerClock clock = new ServerClock();
		for (int i = 0; i < 5; i++) {
			clock.onTimeUpdate(i * 20L, seconds(i));
		}
		assertEquals(20.0, clock.tps(seconds(4.5)), 0.01);
		assertEquals(5.0, clock.tps(seconds(8)), 0.01);
	}

	@Test
	void stallThenBurstIsNotMistakenForServerLag() {
		ServerClock clock = new ServerClock();
		for (int i = 0; i < 5; i++) {
			clock.onTimeUpdate(i * 20L, seconds(i));
		}
		clock.onTimeUpdate(100, seconds(5.6));
		clock.onTimeUpdate(120, seconds(6.0));
		assertEquals(1, clock.recentStalls(seconds(6)));
		assertEquals(0, clock.recentStalls(seconds(90)));
	}

	@Test
	void repeatedSyncInOneTickIsIgnored() {
		ServerClock clock = new ServerClock();
		for (int i = 0; i < 5; i++) {
			clock.onTimeUpdate(i * 20L, seconds(i));
			clock.onTimeUpdate(i * 20L, seconds(i + 0.01));
		}
		assertEquals(20.0, clock.tps(seconds(4.1)), 0.01);
	}

	@Test
	void configSurvivesGarbage(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("milo.json");
		Files.writeString(file, "{\"entityBuffer\":{\"bufferMs\":9999},\"hud\":null}");
		MiloConfig config = MiloConfig.load(file, NOPLogger.NOP_LOGGER);
		assertEquals(100, config.entityBuffer.bufferMs);
		assertTrue(config.hud.enabled);
		Files.writeString(file, "{not json");
		assertEquals(75, MiloConfig.load(file, NOPLogger.NOP_LOGGER).entityBuffer.bufferMs);
		assertTrue(Files.exists(dir.resolve("milo.json.broken")));
	}
}
