package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.milo.features.clock.VisualClock;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Beacon beam scrolling. The beam is extracted in a static helper shared with other beam owners. */
@Mixin(BeaconRenderer.class)
abstract class BeaconRendererMixin {
	@ModifyExpressionValue(method = "extract", require = 1,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getGameTime()J"))
	private static long milo$visualGameTime(long gameTime) {
		return VisualClock.gameTime(gameTime);
	}
}
