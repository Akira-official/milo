package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.clock.VisualClock;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(ClientClockManager.class)
abstract class ClientClockManagerMixin implements VisualClock.Ticker {
	@Shadow
	@Final
	private Map<Holder<WorldClock>, ClientClockManager.ClientClockInstance> clocks;

	@Inject(method = "handleUpdates", at = @At("HEAD"))
	private void milo$beforeSync(long gameTime, Map<Holder<WorldClock>, ClockNetworkState> updates, CallbackInfo ci) {
		if (Feature.VISUAL_CLOCK.active()) {
			VisualClock.beforeSync(clocks.values());
		}
	}

	@Inject(method = "handleUpdates", at = @At("TAIL"))
	private void milo$afterSync(long gameTime, Map<Holder<WorldClock>, ClockNetworkState> updates, CallbackInfo ci) {
		if (Feature.VISUAL_CLOCK.active()) {
			try {
				VisualClock.afterSync(clocks.values());
			} catch (Throwable t) {
				Feature.VISUAL_CLOCK.fail(t);
			}
		}
	}

	@Override
	public void milo$clientTick() {
		VisualClock.onClientTick(clocks.values());
	}
}
