package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.core.Feature;
import dev.milo.features.camera.CameraSmoothing;
import dev.milo.features.hit.HitFeedback;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;

/** Skips only the server's copy of feedback that was already played locally. Every packet is still handled. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	/** Notes how far a server correction moves the player, for the camera to ease across. Vanilla still applies it fully. */
	@WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;setValuesFromPositionPacket(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;Lnet/minecraft/world/entity/Entity;Z)Z"))
	private boolean milo$easeCorrection(PositionMoveRotation change, Set<Relative> relatives, Entity entity, boolean interpolate,
			Operation<Boolean> original) {
		Vec3 before = entity.position();
		boolean result = original.call(change, relatives, entity, interpolate);
		if (Feature.RUBBER_BAND.active()) {
			try {
				CameraSmoothing.onCorrection(before, entity.position());
			} catch (Throwable t) {
				Feature.RUBBER_BAND.fail(t);
			}
		}
		return result;
	}

	@WrapOperation(method = "handleSoundEvent", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"))
	private void milo$skipPlayedSound(ClientLevel level, @Nullable Entity except, double x, double y, double z, Holder<SoundEvent> sound,
			SoundSource source, float volume, float pitch, long seed, Operation<Void> original) {
		if (Feature.HIT_FEEDBACK.active()) {
			try {
				if (HitFeedback.consumeServerSound(sound, source, x, y, z)) {
					return;
				}
			} catch (Throwable t) {
				Feature.HIT_FEEDBACK.fail(t);
			}
		}
		original.call(level, except, x, y, z, sound, source, volume, pitch, seed);
	}

	@WrapOperation(method = "handleAnimate", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/particle/ParticleEngine;createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;)V"))
	private void milo$skipShownCrit(ParticleEngine engine, Entity entity, ParticleOptions particle, Operation<Void> original) {
		if (particle == ParticleTypes.CRIT && Feature.HIT_FEEDBACK.active() && HitFeedback.consumeServerCrit(entity)) {
			return;
		}
		original.call(engine, entity, particle);
	}
}
