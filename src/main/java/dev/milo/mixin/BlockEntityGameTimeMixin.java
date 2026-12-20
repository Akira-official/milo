package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.milo.features.clock.VisualClock;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.blockentity.TheEndGatewayRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Animations of end gateway beams and banners. */
@Mixin({TheEndGatewayRenderer.class, BannerRenderer.class})
abstract class BlockEntityGameTimeMixin {
	@ModifyExpressionValue(method = "extractRenderState", require = 1,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getGameTime()J"))
	private long milo$visualGameTime(long gameTime) {
		return VisualClock.gameTime(gameTime);
	}
}
