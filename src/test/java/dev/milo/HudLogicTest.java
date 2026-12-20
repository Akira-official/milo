package dev.milo;

import dev.milo.hud.History;
import dev.milo.hud.LagAlert;
import dev.milo.hud.LagAlert.State;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HudLogicTest {
	@Test
	void historyKeepsTheNewestInOrder() {
		History history = new History(3);
		assertEquals(0, history.size());
		assertEquals(0.0, history.max());
		for (int i = 1; i <= 5; i++) {
			history.add(i);
		}
		assertEquals(3, history.size());
		assertEquals(3.0, history.get(0));
		assertEquals(5.0, history.get(2));
		assertEquals(5.0, history.max());
		assertThrows(IndexOutOfBoundsException.class, () -> history.get(3));
	}

	@Test
	void historyMaxSkipsMissingSamples() {
		History history = new History(4);
		history.add(Double.NaN);
		history.add(40);
		history.add(Double.NaN);
		assertEquals(40.0, history.max());
		history.clear();
		assertEquals(0, history.size());
	}

	@Test
	void healthyServerShowsNothing() {
		LagAlert alert = new LagAlert();
		for (double t = 0; t < 10; t += 0.05) {
			assertEquals(State.NONE, alert.update(t, 0.05, 20.0, 20.0));
		}
	}

	@Test
	void slowServerShowsAfterAMomentAndClearsLater() {
		LagAlert alert = new LagAlert();
		assertEquals(State.NONE, alert.update(0.0, 0.1, 10.0, 20.0));
		assertEquals(State.NONE, alert.update(0.4, 0.1, 10.0, 20.0));
		assertEquals(State.SERVER_SLOW, alert.update(0.6, 0.1, 10.0, 20.0));
		// Recovered: the notice lingers briefly, then goes.
		assertEquals(State.SERVER_SLOW, alert.update(1.0, 0.1, 20.0, 20.0));
		assertEquals(State.SERVER_SLOW, alert.update(2.9, 0.1, 20.0, 20.0));
		assertEquals(State.NONE, alert.update(3.1, 0.1, 20.0, 20.0));
	}

	@Test
	void aSingleBlipNeverShows() {
		LagAlert alert = new LagAlert();
		alert.update(0.0, 0.1, 20.0, 20.0);
		alert.update(0.1, 0.1, 9.0, 20.0);
		assertEquals(State.NONE, alert.update(0.3, 0.1, 20.0, 20.0));
		assertEquals(State.NONE, alert.update(1.0, 0.1, 20.0, 20.0));
	}

	@Test
	void networkStallIsDetected() {
		LagAlert alert = new LagAlert();
		assertEquals(State.NONE, alert.update(0.0, 1.2, 20.0, 20.0));
		assertEquals(State.STALLED, alert.update(0.3, 1.6, 20.0, 20.0));
		// Data flows again: the notice lingers, then goes.
		assertEquals(State.STALLED, alert.update(0.4, 0.0, 20.0, 20.0));
		assertEquals(State.NONE, alert.update(2.5, 0.0, 20.0, 20.0));
	}

	@Test
	void slowServerSilenceIsNotAStall() {
		// At 5 TPS time updates come every 4 s, so 3 s without data is normal there.
		assertEquals(State.SERVER_SLOW, LagAlert.detect(3.0, 5.0, 20.0));
		assertEquals(State.STALLED, LagAlert.detect(7.0, 5.0, 20.0));
	}

	@Test
	void deliberatelySlowTickRateIsNotLag() {
		// A server set to /tick rate 10 has a target of 10: running at 10 is healthy.
		assertEquals(State.NONE, LagAlert.detect(0.1, 10.0, 10.0));
	}

	@Test
	void unmeasuredTpsOnlyReportsStalls() {
		assertEquals(State.NONE, LagAlert.detect(0.5, Double.NaN, 20.0));
		assertEquals(State.STALLED, LagAlert.detect(1.6, Double.NaN, 20.0));
	}

	@Test
	void stallReplacesSlowNoticeImmediately() {
		LagAlert alert = new LagAlert();
		alert.update(0.0, 0.1, 10.0, 20.0);
		assertEquals(State.SERVER_SLOW, alert.update(1.0, 0.1, 10.0, 20.0));
		assertEquals(State.STALLED, alert.update(1.1, 3.5, 10.0, 20.0));
	}
}
