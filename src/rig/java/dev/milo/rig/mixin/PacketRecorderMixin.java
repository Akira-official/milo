package dev.milo.rig.mixin;

import dev.milo.rig.RigServer;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records everything the client sends, as the server sees it. */
@Mixin(Connection.class)
abstract class PacketRecorderMixin {
	@Shadow
	@Final
	private PacketFlow receiving;

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
	private void rig$record(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
		if (receiving == PacketFlow.SERVERBOUND) {
			RigServer.record(packet);
		}
	}
}
