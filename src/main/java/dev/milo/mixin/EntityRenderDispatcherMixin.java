package dev.milo.mixin;

import dev.milo.features.instant.Ghosts;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leaves out a server entity while its ghost is still drawn in its place. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void milo$hideStoodIn(E entity, Frustum frustum, double x, double y, double z, float partialTicks,
			CallbackInfoReturnable<Boolean> cir) {
		if (Ghosts.hidden(entity)) {
			cir.setReturnValue(false);
		}
	}
}
