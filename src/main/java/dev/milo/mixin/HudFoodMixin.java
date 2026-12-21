package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.features.instant.FoodPreview;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws the hunger bar with the food just eaten, until the server confirms it. Only the drawing reads this. */
@Mixin(Hud.class)
abstract class HudFoodMixin {
	@WrapOperation(method = "extractFood", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;getFoodLevel()I"))
	private int milo$predictedFood(FoodData food, Operation<Integer> original) {
		return FoodPreview.display(original.call(food));
	}
}
