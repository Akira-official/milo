package dev.milo.features.instant;

import dev.milo.core.Feature;
import dev.milo.features.entity.EntityBuffer;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayDeque;

/**
 * While the entity buffer draws other players and mobs slightly in the past, their swings, hurt flashes and sounds
 * are delayed by the same amount, so a swing lines up with the step it was made on. The player's own entity is
 * never delayed, and nothing the client sends depends on these effects.
 */
public final class EffectSync {
	private static final double MIN_DELAY_MS = 5.0;
	private static final int MAX_QUEUED = 256;

	private static final ArrayDeque<Runnable> TASKS = new ArrayDeque<>();
	private static final LongArrayFIFOQueue DUE = new LongArrayFIFOQueue();
	private static long lastDue;
	private static boolean replaying;

	private EffectSync() {
	}

	/**
	 * Called on the main thread by a packet handler about to show an effect on {@code entity}. Returns true when
	 * the handler was queued to run again later and must stop now.
	 */
	public static boolean defer(Entity entity, Runnable handler) {
		if (replaying || entity == null || !Feature.SYNC_EFFECTS.active()) {
			return false;
		}
		try {
			Minecraft minecraft = Minecraft.getInstance();
			if (!(entity instanceof LivingEntity) || minecraft.player == null || entity == minecraft.player
					|| entity.getRootVehicle() == minecraft.player.getRootVehicle()
					|| !EntityBuffer.isBuffered(entity) || TASKS.size() >= MAX_QUEUED) {
				return false;
			}
			double delayMs = EntityBuffer.blend() * EntityBuffer.bufferMs();
			if (delayMs < MIN_DELAY_MS) {
				return false;
			}
			// Keep the server's order even if the buffer size changed in between.
			long due = Math.max(lastDue, System.nanoTime() + (long) (delayMs * 1_000_000L));
			lastDue = due;
			TASKS.add(handler);
			DUE.enqueue(due);
			return true;
		} catch (Throwable t) {
			Feature.SYNC_EFFECTS.fail(t);
			return false;
		}
	}

	public static boolean defer(int entityId, Runnable handler) {
		if (replaying || !Feature.SYNC_EFFECTS.active()) {
			return false;
		}
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && defer(level.getEntity(entityId), handler);
	}

	/** Called once per frame: runs every effect whose time has come. */
	public static void runDue() {
		if (TASKS.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		boolean off = !Feature.SYNC_EFFECTS.active();
		while (!TASKS.isEmpty() && (off || DUE.firstLong() <= now)) {
			Runnable task = TASKS.poll();
			DUE.dequeueLong();
			replaying = true;
			try {
				task.run();
			} catch (Throwable t) {
				Feature.SYNC_EFFECTS.fail(t);
			} finally {
				replaying = false;
			}
		}
	}

	/** Effects for a world that is gone are dropped. */
	public static void clear() {
		TASKS.clear();
		DUE.clear();
		lastDue = 0L;
	}
}
