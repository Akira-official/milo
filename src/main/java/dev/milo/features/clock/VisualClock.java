package dev.milo.features.clock;

import dev.milo.config.MiloConfig;
import dev.milo.core.Feature;
import dev.milo.core.Frame;
import dev.milo.core.Milo;
import dev.milo.features.entity.EntityMotion;
import net.minecraft.client.ClientClockManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;

/**
 * Keeps time-driven visuals moving at normal speed while the server is slow. Game time on the client is only
 * used for drawing, so it never runs backwards here. Sky time is allowed to run ahead of the server by a bounded
 * amount and drifts back once the server recovers. Gameplay never reads these values.
 */
public final class VisualClock {
	/** A bigger jump than this is a new world or {@code /time set}, not lag. */
	private static final long MAX_LAG_TICKS = 400;
	private static final double MAX_LIMB_SCALE = 3.0;
	private static final long TRACK_FRESH_NANOS = 250_000_000L;

	private static long gameOffset;

	/** Attached to each client clock by mixin. */
	public interface Offset {
		double milo$offset();

		void milo$setOffset(double ticks);

		long milo$before();

		void milo$setBefore(long ticks);
	}

	/** Attached to the client clock manager by mixin. */
	public interface Ticker {
		void milo$clientTick();
	}

	private VisualClock() {
	}

	public static long gameTime(long serverGameTime) {
		return Feature.VISUAL_CLOCK.active() && Milo.config().visualClock.cloudsAndEffects ? serverGameTime + gameOffset : serverGameTime;
	}

	/** The server overwrote the client's game time. Whatever was taken away is kept as a visual offset. */
	public static void onServerGameTime(long clientTime, long serverTime) {
		long taken = clientTime - serverTime;
		gameOffset = Math.abs(gameOffset + taken) > MAX_LAG_TICKS * 50 || Math.abs(taken) > MAX_LAG_TICKS ? 0 : gameOffset + taken;
	}

	public static void beforeSync(Collection<ClientClockManager.ClientClockInstance> clocks) {
		for (ClientClockManager.ClientClockInstance clock : clocks) {
			((Offset) clock).milo$setBefore(clock.totalTicks());
		}
	}

	public static void afterSync(Collection<ClientClockManager.ClientClockInstance> clocks) {
		double cap = maxSkyOffset();
		for (ClientClockManager.ClientClockInstance clock : clocks) {
			Offset offset = (Offset) clock;
			long taken = offset.milo$before() - clock.totalTicks();
			double next = offset.milo$offset() + taken;
			offset.milo$setOffset(Math.abs(taken) > MAX_LAG_TICKS ? 0.0 : Math.clamp(next, -cap, cap));
		}
	}

	/**
	 * Once per client tick. While the server is slow, the drawn sky keeps normal speed until it is far ahead, then
	 * slows down gradually. Once the server has recovered it eases back to the server's time.
	 */
	public static void onClientTick(Collection<ClientClockManager.ClientClockInstance> clocks) {
		double cap = maxSkyOffset();
		double speed = Math.min(Frame.tps() / Milo.CONNECTION.clock.targetTps(), 1.0);
		for (ClientClockManager.ClientClockInstance clock : clocks) {
			Offset offset = (Offset) clock;
			double value = offset.milo$offset();
			if (value == 0.0 || clock.isPaused()) {
				continue;
			}
			if (cap <= 0.0) {
				offset.milo$setOffset(0.0);
				continue;
			}
			double fill = Math.abs(value) / cap;
			double toward = Frame.serverIsSlow() ? (1.0 - speed) * fill * fill : 0.5;
			double next = value > 0.0 ? Math.max(value - toward, 0.0) : Math.min(value + toward, 0.0);
			offset.milo$setOffset(next);
		}
	}

	private static double maxSkyOffset() {
		MiloConfig.VisualClock config = Milo.config().visualClock;
		return config.sky ? config.skyMaxDriftSeconds * Milo.CONNECTION.clock.targetTps() : 0.0;
	}

	public static long skyTicks(Object clock, long serverTicks) {
		if (clock instanceof Offset offset && Feature.VISUAL_CLOCK.active()) {
			return serverTicks + (long) Math.floor(offset.milo$offset());
		}
		return serverTicks;
	}

	/**
	 * Limb swing is driven by distance per client tick. Server-simulated mobs move less per client tick on a slow
	 * server, so their legs slow down too. Uses the server-tick speed from the entity buffer where available.
	 */
	public static float limbDistance(LivingEntity entity, float distance) {
		if (!Milo.config().visualClock.mobLimbs || !Frame.serverIsSlow() || !entity.level().isClientSide()
				|| entity instanceof Player || entity.isLocalInstanceAuthoritative()) {
			return distance;
		}
		EntityMotion motion = ((EntityMotion.Holder) entity).milo$motion();
		if (motion != null && Feature.ENTITY_BUFFER.active() && motion.track().sampledSince(System.nanoTime() - TRACK_FRESH_NANOS)) {
			return (float) motion.track().horizontalSpeedPerTick();
		}
		double scale = Math.min(Milo.CONNECTION.clock.targetTps() / Math.max(Frame.tps(), 1.0), MAX_LIMB_SCALE);
		return (float) (distance * scale);
	}
}
