package dev.milo.features.container;

import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Vanilla already shows container clicks instantly. This marks the slots the server then corrects, so an item
 * that jumps back is noticed instead of looking like a glitch.
 */
public final class ContainerFeedback {
	private static final long PREDICTION_MEMORY_NANOS = 3_000_000_000L;

	/** Attached to every slot by mixin. */
	public interface Marks {
		long milo$predictedAt();

		void milo$setPredictedAt(long nanos);

		long milo$correctedAt();

		void milo$setCorrectedAt(long nanos);
	}

	private ContainerFeedback() {
	}

	public static void onPredicted(Slot slot, long now) {
		((Marks) slot).milo$setPredictedAt(now);
	}

	/** The server is setting a slot. Called before it is applied. */
	public static void onServerSlot(Slot slot, ItemStack server) {
		Marks marks = (Marks) slot;
		long predicted = marks.milo$predictedAt();
		if (predicted == 0L) {
			return;
		}
		marks.milo$setPredictedAt(0L);
		long now = System.nanoTime();
		if (now - predicted < PREDICTION_MEMORY_NANOS && !ItemStack.matches(slot.getItem(), server)) {
			marks.milo$setCorrectedAt(now);
			PredictionLog.rejected(Feature.CONTAINER_FEEDBACK, "slot " + slot.index + " now holds", server);
		}
	}

	public static void drawCorrection(GuiGraphicsExtractor graphics, Slot slot, int x, int y) {
		long corrected = ((Marks) slot).milo$correctedAt();
		if (corrected == 0L) {
			return;
		}
		double t = (System.nanoTime() - corrected) / 1.0e6 / Milo.config().containerFeedback.fadeMs;
		if (t >= 1.0) {
			((Marks) slot).milo$setCorrectedAt(0L);
			return;
		}
		int alpha = (int) (0x90 * (1.0 - t) * (1.0 - t));
		graphics.fill(x, y, x + 16, y + 16, alpha << 24 | 0xFFD27A);
	}
}
