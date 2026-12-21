package dev.milo.features.entity;

import dev.milo.config.MiloConfig;
import dev.milo.core.Feature;
import dev.milo.core.Frame;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.PositionStep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Draws entities at a smoother position than vanilla while the server or connection is uneven.
 *
 * <p>Only the render state is moved. The entity's real position, hitbox and everything derived from them stay
 * exactly as vanilla has them, so targeting and outgoing packets are unaffected.
 */
public final class EntityBuffer {
	private static final long UNEVEN_MEMORY_NANOS = 5_000_000_000L;
	private static final double CORRECTION_DECAY_SECONDS = 0.1;
	private static final double MAX_CORRECTION_SQ = 4.0 * 4.0;
	/** Silence on the whole connection for this long means data is missing, not that entities stopped. */
	private static final double SILENCE_SECONDS = 0.1;

	private static long lastUneven;
	private static boolean everUneven;
	private static double blend;
	private static double extrapolationTicks;
	private static double steadyTicks;

	/** Spread of entity update arrival times on this connection. */
	public static final ArrivalJitter JITTER = new ArrivalJitter();
	private static final double ADAPTIVE_MIN_MS = 50.0;
	/** With steady prediction covering a late update, the buffer only has to absorb the jitter of turns and stops. */
	private static final double STEADY_ADAPTIVE_MIN_MS = 35.0;
	/** How long a steadily moving entity may run on past its last update. */
	private static final double STEADY_RUN_ON_MS = 100.0;
	private static final double ADAPTIVE_MAX_MS = 100.0;

	private EntityBuffer() {
	}

	/** The playback buffer in use: sized from measured jitter when adaptive, else the configured value. */
	public static double bufferMs() {
		MiloConfig.EntityBuffer config = Milo.config().entityBuffer;
		double min = Feature.STEADY_PREDICTION.active() ? STEADY_ADAPTIVE_MIN_MS : ADAPTIVE_MIN_MS;
		return config.adaptive ? JITTER.bufferMs(min, ADAPTIVE_MAX_MS) : config.bufferMs;
	}

	/** Forget everything learned about the last connection. */
	public static void reset() {
		JITTER.reset();
		everUneven = false;
		blend = 0.0;
	}

	public static void beginFrame() {
		MiloConfig.EntityBuffer config = Milo.config().entityBuffer;
		if (Frame.serverIsSlow()) {
			markUneven(Frame.nanos());
		}
		boolean wanted = config.alwaysOn || everUneven && Frame.nanos() - lastUneven < UNEVEN_MEMORY_NANOS;
		blend = Math.clamp(blend + (wanted ? Frame.seconds() * 4.0 : -Frame.seconds()), 0.0, 1.0);
		boolean silent = Milo.CONNECTION.secondsSinceInbound(Frame.nanos()) > SILENCE_SECONDS;
		extrapolationTicks = silent ? config.extrapolationMs / 1000.0 * Frame.tps() : 0.0;
		steadyTicks = Feature.STEADY_PREDICTION.active() ? Math.min(STEADY_RUN_ON_MS, config.extrapolationMs) / 1000.0 * Frame.tps() : 0.0;
	}

	private static void markUneven(long now) {
		lastUneven = now;
		everUneven = true;
	}

	/** Whether this entity is currently drawn from the buffer, and so slightly in the past. */
	public static boolean isBuffered(Entity entity) {
		if (blend <= 0.0) {
			return false;
		}
		Entity root = entity.getRootVehicle();
		EntityMotion motion = ((EntityMotion.Holder) root).milo$motion();
		return motion != null && !motion.track.isEmpty() && root.getInterpolation() != InterpolationHandler.NO_OP;
	}

	/** How strongly the buffer currently applies, from 0 (pure vanilla) to 1. */
	public static double blend() {
		return blend;
	}

	/** Called when the server moves an entity, before vanilla handles it. */
	public static void onServerMove(Entity entity, PositionPath path) {
		if (!handles(entity)) {
			return;
		}
		EntityMotion.Holder holder = (EntityMotion.Holder) entity;
		EntityMotion motion = holder.milo$motion();
		if (motion == null) {
			motion = new EntityMotion();
			holder.milo$setMotion(motion);
		}
		if (entity.getInterpolation() == InterpolationHandler.NO_OP) {
			correct(entity, motion, path.endPosition());
		} else {
			record(entity, motion.track, path);
		}
	}

	private static boolean handles(Entity entity) {
		MiloConfig.EntityBuffer config = Milo.config().entityBuffer;
		if (entity instanceof Player) {
			return config.players && entity != Minecraft.getInstance().player;
		}
		if (entity instanceof Projectile) {
			return config.projectiles;
		}
		return config.mobs && !(entity instanceof Display);
	}

	private static void record(Entity entity, EntityTrack track, PositionPath path) {
		long now = System.nanoTime();
		double tps = Milo.CONNECTION.clock.tps(now);
		double buffer = bufferMs() / 1000.0 * tps;
		if (path instanceof PositionPath.Stepped stepped) {
			List<PositionStep> steps = stepped.steps();
			int total = 0;
			for (int i = 0; i < steps.size(); i++) {
				total += steps.get(i).tickOffset();
			}
			track.beginPacket(now, entity.getX(), entity.getY(), entity.getZ(), total, buffer, tps);
			for (int i = 0; i < steps.size(); i++) {
				Vec3 position = steps.get(i).position();
				track.step(steps.get(i).tickOffset(), position.x, position.y, position.z);
			}
		} else {
			int interval = Math.clamp(entity.getType().updateInterval(), 1, 20);
			Vec3 position = path.endPosition();
			track.beginPacket(now, entity.getX(), entity.getY(), entity.getZ(), interval, buffer, tps);
			track.step(interval, position.x, position.y, position.z);
		}
		track.endPacket();
		double gapError = track.gapErrorTicks();
		if (!Double.isNaN(gapError) && tps > 0.0) {
			JITTER.add(gapError / tps * 1000.0);
		}
		if (track.wasEarly() || track.wasLate()) {
			markUneven(now);
		}
		PredictionLog.made(Feature.ENTITY_BUFFER);
	}

	private static void correct(Entity entity, EntityMotion motion, Vec3 target) {
		double dx = entity.getX() - target.x;
		double dy = entity.getY() - target.y;
		double dz = entity.getZ() - target.z;
		double distanceSq = dx * dx + dy * dy + dz * dz;
		if (distanceSq > MAX_CORRECTION_SQ) {
			motion.errorX = motion.errorY = motion.errorZ = 0.0;
			return;
		}
		if (distanceSq < 1.0e-6) {
			return;
		}
		long now = System.nanoTime();
		double remaining = remaining(motion, now);
		motion.errorX = motion.errorX * remaining + dx;
		motion.errorY = motion.errorY * remaining + dy;
		motion.errorZ = motion.errorZ * remaining + dz;
		motion.errorSince = now;
		motion.errorTick = entity.tickCount;
	}

	private static double remaining(EntityMotion motion, long now) {
		return Math.exp(-(now - motion.errorSince) / 1.0e9 / CORRECTION_DECAY_SECONDS);
	}

	public static void apply(Entity entity, EntityRenderState state, float partialTicks) {
		Minecraft minecraft = Minecraft.getInstance();
		// Riders must move with what carries them, and nothing the player is attached to may drift from the camera.
		Entity root = entity.getRootVehicle();
		EntityMotion motion = ((EntityMotion.Holder) root).milo$motion();
		if (motion == null || root == minecraft.getCameraEntity() || minecraft.isPaused()
				|| minecraft.player != null && minecraft.player.getRootVehicle() == root) {
			return;
		}

		double dx;
		double dy;
		double dz;
		if (root.getInterpolation() == InterpolationHandler.NO_OP) {
			if (motion.errorX == 0.0 && motion.errorY == 0.0 && motion.errorZ == 0.0) {
				return;
			}
			double strength = remaining(motion, Frame.nanos());
			if (strength < 0.01) {
				motion.errorX = motion.errorY = motion.errorZ = 0.0;
				return;
			}
			// Vanilla itself slides into the corrected position during the tick in which it arrived.
			if (motion.errorTick == root.tickCount) {
				strength *= partialTicks;
			}
			dx = motion.errorX * strength;
			dy = motion.errorY * strength;
			dz = motion.errorZ * strength;
		} else {
			if (blend <= 0.0 || motion.track.isEmpty()) {
				return;
			}
			EntityTrack track = motion.track;
			if (track.settled(Frame.nanos())) {
				return; // at rest where the server put it: vanilla draws the same
			}
			MiloConfig.EntityBuffer config = Milo.config().entityBuffer;
			track.sample(Frame.nanos(), Frame.tps(), extrapolationTicks, config.maxExtrapolationBlocks, steadyTicks);
			dx = (track.x - lerp(partialTicks, root.xOld, root.getX())) * blend;
			dy = (track.y - lerp(partialTicks, root.yOld, root.getY())) * blend;
			dz = (track.z - lerp(partialTicks, root.zOld, root.getZ())) * blend;
			double distanceSq = dx * dx + dy * dy + dz * dz;
			double max = config.maxOffsetBlocks;
			if (distanceSq > max * max) {
				double scale = max / Math.sqrt(distanceSq);
				dx *= scale;
				dy *= scale;
				dz *= scale;
			}
		}

		state.x += dx;
		state.y += dy;
		state.z += dz;
		if (state.leashStates != null) {
			for (int i = 0; i < state.leashStates.size(); i++) {
				EntityRenderState.LeashState leash = state.leashStates.get(i);
				leash.start = leash.start.add(dx, dy, dz);
			}
		}
	}

	private static double lerp(float t, double from, double to) {
		return from + (to - from) * t;
	}
}
