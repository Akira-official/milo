package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.features.clock.VisualClock;
import net.minecraft.client.ClientClockManager;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Shadow
	public abstract ClientClockManager clockManager();

	@Inject(method = "handleBlockChangedAck", at = @At("HEAD"))
	private void milo$timeAck(int sequence, CallbackInfo ci) {
		Milo.CONNECTION.onSequenceAck(sequence);
	}

	@Inject(method = "setTimeFromServer", at = @At("HEAD"))
	private void milo$keepVisualTime(long gameTime, CallbackInfo ci) {
		VisualClock.onServerGameTime(((ClientLevel) (Object) this).getGameTime(), gameTime);
	}

	@Inject(method = "tickTime", at = @At("TAIL"))
	private void milo$slewSky(CallbackInfo ci) {
		if (Feature.VISUAL_CLOCK.active()) {
			try {
				((VisualClock.Ticker) clockManager()).milo$clientTick();
			} catch (Throwable t) {
				Feature.VISUAL_CLOCK.fail(t);
			}
		}
	}
}
