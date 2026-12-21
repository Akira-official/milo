package dev.milo.features.instant;

import dev.milo.core.Feature;
import dev.milo.core.PredictionLog;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;

/**
 * Fills the hunger bar the moment eating finishes, instead of one round trip later. Only the bar is drawn
 * differently: the player keeps eating, and stops, exactly when the server says so, as in vanilla.
 */
public final class FoodPreview {
	private static boolean predicting;
	private static boolean usedUp;
	private static int predicted;
	private static long until;

	private FoodPreview() {
	}

	/** Called once per client tick. */
	public static void tick(LocalPlayer player) {
		long now = System.nanoTime();
		int actual = player.getFoodData().getFoodLevel();
		if (predicting && (actual >= predicted || now > until)) {
			if (actual < predicted) {
				PredictionLog.rejected(Feature.INSTANT_FOOD, "food not confirmed", null);
			}
			predicting = false;
		}
		if (!player.isUsingItem()) {
			usedUp = false;
			return;
		}
		// Vanilla counts the use down on the client too, but only the server finishes it.
		if (usedUp || player.getUseItemRemainingTicks() > 0) {
			return;
		}
		usedUp = true;
		FoodProperties food = player.getUseItem().get(DataComponents.FOOD);
		if (food == null || food.nutrition() <= 0 || player.getAbilities().instabuild) {
			return;
		}
		predicted = Math.min(20, actual + food.nutrition());
		if (predicted > actual) {
			predicting = true;
			until = now + Instant.replyNanos();
			PredictionLog.made(Feature.INSTANT_FOOD);
		}
	}

	/** The food level to draw. */
	public static int display(int actual) {
		return predicting && Feature.INSTANT_FOOD.active() ? Math.max(actual, predicted) : actual;
	}

	public static void clear() {
		predicting = false;
		usedUp = false;
	}
}
