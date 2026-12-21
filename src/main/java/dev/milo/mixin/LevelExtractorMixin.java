package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.core.Frame;
import dev.milo.features.entity.EntityBuffer;
import dev.milo.features.instant.EffectSync;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@Inject(method = "extract", at = @At("HEAD"))
	private void milo$beginFrame(DeltaTracker deltaTracker, Camera camera, float partialTicks, CallbackInfo ci) {
		Frame.begin();
		if (Feature.ENTITY_BUFFER.active()) {
			EntityBuffer.beginFrame();
		}
		EffectSync.runDue();
	}
}
