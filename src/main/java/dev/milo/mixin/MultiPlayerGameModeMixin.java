package dev.milo.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
	@Inject(method = "startPrediction", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
	private void milo$timeAction(ClientLevel level, PredictiveAction action, CallbackInfo ci, @Local(name = "sequence") int sequence) {
		Milo.CONNECTION.onSequenceSent(sequence);
		PredictionLog.made(Feature.BLOCK_REVERT);
	}
}
