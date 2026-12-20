package dev.milo.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.timeline.AttributeTrack;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(AttributeTrack.class)
abstract class AttributeTrackMixin {
	/** Only client-side samplers of {@code visual/*} attributes, such as sun angle and sky colour. */
	@Inject(method = "bakeSampler", at = @At("RETURN"))
	private void milo$markVisual(EnvironmentAttribute<?> attribute, Holder<WorldClock> clock, Optional<Integer> periodTicks,
			ClockManager clockManager, CallbackInfoReturnable<AttributeTrackSampler<?, ?>> cir) {
		if (!(clockManager instanceof net.minecraft.client.ClientClockManager)) {
			return;
		}
		Identifier id = BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.getKey(attribute);
		if (id != null && id.getNamespace().equals("minecraft") && id.getPath().startsWith("visual/")) {
			((dev.milo.features.clock.VisualSampler) cir.getReturnValue()).milo$markVisual();
		}
	}
}
