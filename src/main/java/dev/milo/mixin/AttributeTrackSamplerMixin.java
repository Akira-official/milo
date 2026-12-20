package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.features.clock.VisualClock;
import dev.milo.features.clock.VisualSampler;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Samplers for {@code visual/*} attributes read the drawn sky time. Gameplay attributes keep the server's time. */
@Mixin(AttributeTrackSampler.class)
abstract class AttributeTrackSamplerMixin implements VisualSampler {
	@Unique
	private boolean milo$visual;

	@Override
	public void milo$markVisual() {
		milo$visual = true;
	}

	@WrapOperation(method = {"sampleArgument", "applyTimeBased"},
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/clock/ClockInstance;totalTicks()J"))
	private long milo$visualTime(ClockInstance clock, Operation<Long> original) {
		long ticks = original.call(clock);
		return milo$visual ? VisualClock.skyTicks(clock, ticks) : ticks;
	}
}
