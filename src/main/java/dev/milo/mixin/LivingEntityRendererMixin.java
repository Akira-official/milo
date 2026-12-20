package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.hit.HitFeedback;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void milo$predictedFlash(T entity, S state, float partialTicks, CallbackInfo ci) {
		if (!state.hasRedOverlay && Feature.HIT_FEEDBACK.active() && HitFeedback.showsFlash(entity)) {
			state.hasRedOverlay = true;
		}
	}
}
