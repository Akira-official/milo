package dev.milo.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.milo.core.Feature;
import dev.milo.features.entity.EntityBuffer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
	/** Before the shadow is worked out, so it follows the drawn position. */
	@Inject(
			method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;finalizeRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)V"))
	private void milo$moveDrawnPosition(T entity, float partialTicks, CallbackInfoReturnable<S> cir, @Local S state) {
		if (Feature.ENTITY_BUFFER.active()) {
			try {
				EntityBuffer.apply(entity, state, partialTicks);
			} catch (Throwable t) {
				Feature.ENTITY_BUFFER.fail(t);
			}
		}
	}
}
