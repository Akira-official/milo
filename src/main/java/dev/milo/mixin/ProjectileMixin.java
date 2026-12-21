package dev.milo.mixin;

import dev.milo.features.instant.Ghosts;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A ghost projectile never affects anything it hits: it just disappears, as the real one will when it gets there.
 * Ghost arrows and tridents may still stick in blocks, which only changes how they are drawn.
 */
@Mixin(Projectile.class)
abstract class ProjectileMixin {
	@Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true)
	private void milo$ghostImpact(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
		Projectile self = (Projectile) (Object) this;
		if (!Ghosts.isGhost(self)) {
			return;
		}
		if (self instanceof AbstractArrow && hit.getType() == HitResult.Type.BLOCK) {
			return;
		}
		Ghosts.impact(self);
		cir.setReturnValue(ProjectileDeflection.NONE);
	}
}
