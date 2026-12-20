package dev.milo.mixin;

import com.mojang.authlib.GameProfile;
import dev.milo.core.Milo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerInfo.class)
abstract class PlayerInfoMixin {
	@Shadow
	@Final
	private GameProfile profile;

	@Inject(method = "setLatency", at = @At("TAIL"))
	private void milo$samplePing(int latency, CallbackInfo ci) {
		if (Minecraft.getInstance().isLocalPlayer(profile.id())) {
			Milo.CONNECTION.onPing(latency);
		}
	}
}
