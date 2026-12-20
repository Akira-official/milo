package dev.milo.mixin;

import dev.milo.core.Milo;
import net.minecraft.client.multiplayer.PingDebugMonitor;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla only pings while its F3 chart is open. When it does, the result is worth using. */
@Mixin(PingDebugMonitor.class)
abstract class PingDebugMonitorMixin {
	@Inject(method = "onPongReceived", at = @At("TAIL"))
	private void milo$samplePing(ClientboundPongResponsePacket packet, CallbackInfo ci) {
		Milo.CONNECTION.onPing(Util.getMillis() - packet.time());
	}
}
