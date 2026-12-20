package dev.milo.mixin;

import dev.milo.core.Milo;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Timestamps incoming packets on the network thread, before they wait for the next frame. Reads only. */
@Mixin(Connection.class)
abstract class ConnectionMixin {
	@Shadow
	@Final
	private PacketFlow receiving;

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
	private void milo$observe(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
		if (receiving == PacketFlow.CLIENTBOUND) {
			Milo.CONNECTION.onInbound();
			if (packet instanceof ClientboundSetTimePacket time) {
				Milo.CONNECTION.clock.onTimeUpdate(time.gameTime(), System.nanoTime());
			}
		}
	}
}
