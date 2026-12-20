package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.clock.VisualClock;
import dev.milo.features.hit.HitFeedback;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin implements HitFeedback.Flash {
	@Unique
	private long milo$flashUntil;

	@Override
	public long milo$flashUntil() {
		return milo$flashUntil;
	}

	@Override
	public void milo$setFlashUntil(long nanos) {
		milo$flashUntil = nanos;
	}

	@Inject(method = "handleDamageEvent", at = @At("HEAD"))
	private void milo$hitConfirmed(DamageSource source, CallbackInfo ci) {
		if (milo$flashUntil != 0L) {
			HitFeedback.onDamageEvent((LivingEntity) (Object) this);
		}
	}

	@ModifyArg(method = "calculateEntityAnimation",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;updateWalkAnimation(F)V"))
	private float milo$limbSpeed(float distance) {
		if (!Feature.VISUAL_CLOCK.active()) {
			return distance;
		}
		try {
			return VisualClock.limbDistance((LivingEntity) (Object) this, distance);
		} catch (Throwable t) {
			Feature.VISUAL_CLOCK.fail(t);
			return distance;
		}
	}
}
