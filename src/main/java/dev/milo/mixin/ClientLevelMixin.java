package dev.milo.mixin;

import dev.milo.core.Milo;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "handleBlockChangedAck", at = @At("HEAD"))
	private void milo$timeAck(int sequence, CallbackInfo ci) {
		Milo.CONNECTION.onSequenceAck(sequence);
	}
}
