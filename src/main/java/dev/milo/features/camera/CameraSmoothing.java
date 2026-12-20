package dev.milo.features.camera;

import dev.milo.config.MiloConfig;
import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Rubber-band smoothing: when the server sets the player back, the camera glides to the corrected position over a
 * moment instead of cutting to it. Only the view is eased. The player's position is corrected at once and the server
 * is answered exactly as vanilla answers it.
 */
public final class CameraSmoothing {
	private static final RubberBand BAND = new RubberBand();

	private CameraSmoothing() {
	}

	/** Called on the main thread with the player's position just before and just after a server correction. */
	public static void onCorrection(Vec3 before, Vec3 after) {
		MiloConfig.RubberBand config = Milo.config().rubberBand;
		boolean eased = BAND.correct(System.nanoTime(), before.x - after.x, before.y - after.y, before.z - after.z,
				config.durationMs * 1_000_000L, config.maxBlocks);
		if (eased) {
			PredictionLog.rejected(Feature.RUBBER_BAND, "position corrected by " + before.distanceTo(after), null);
		}
	}

	/** Works out this frame's offset. Returns false when there is none; otherwise read {@link #x()}, {@link #y()}, {@link #z()}. */
	public static boolean sample(Entity cameraEntity, Entity player) {
		return cameraEntity == player && BAND.sample(System.nanoTime());
	}

	public static double x() {
		return BAND.x;
	}

	public static double y() {
		return BAND.y;
	}

	public static double z() {
		return BAND.z;
	}

	public static void clear() {
		BAND.cancel();
	}
}
