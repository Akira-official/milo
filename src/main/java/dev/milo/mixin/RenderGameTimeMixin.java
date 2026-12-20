package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.milo.features.clock.VisualClock;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Game time as read for drawing only: clouds, glint and other shader animation, rain and snow. */
@Mixin({LevelExtractor.class, WeatherEffectRenderer.class})
abstract class RenderGameTimeMixin {
	@ModifyExpressionValue(method = {"extract", "extractRenderState"}, require = 1, allow = 3,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getGameTime()J"))
	private long milo$visualGameTime(long gameTime) {
		return VisualClock.gameTime(gameTime);
	}
}
