package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.core.Feature;
import dev.milo.features.camera.CameraSmoothing;
import dev.milo.features.instant.ContainerPreview;
import dev.milo.features.instant.EffectSync;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import dev.milo.features.instant.Instant;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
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
	@Shadow
	private ClientLevel level;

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
		if (Instant.consumeEcho(sound.value(), x, y, z)) {
			return;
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

	private static final String ENSURE_THREAD = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

	/** Skips the server's copy of a sound tied to an entity (a thrown trident) that was already played early. */
	@Inject(method = "handleSoundEntityEvent", at = @At(value = "INVOKE", target = ENSURE_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void milo$entitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		Entity entity = level.getEntity(packet.getId());
		if (entity == null) {
			return;
		}
		if (Instant.consumeEcho(packet.getSound().value(), entity.getX(), entity.getY(), entity.getZ())) {
			ci.cancel();
			return;
		}
		if (EffectSync.defer(entity, () -> self().handleSoundEntityEvent(packet))) {
			ci.cancel();
		}
	}

	@Inject(method = "handleAnimate", at = @At(value = "INVOKE", target = ENSURE_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void milo$syncAnimate(ClientboundAnimatePacket packet, CallbackInfo ci) {
		if (EffectSync.defer(packet.getId(), () -> self().handleAnimate(packet))) {
			ci.cancel();
		}
	}

	@Inject(method = "handleHurtAnimation", at = @At(value = "INVOKE", target = ENSURE_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void milo$syncHurt(ClientboundHurtAnimationPacket packet, CallbackInfo ci) {
		if (EffectSync.defer(packet.id(), () -> self().handleHurtAnimation(packet))) {
			ci.cancel();
		}
	}

	@Inject(method = "handleEntityEvent", at = @At(value = "INVOKE", target = ENSURE_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void milo$syncEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		if (EffectSync.defer(packet.getEntity(level), () -> self().handleEntityEvent(packet))) {
			ci.cancel();
		}
	}

	@Inject(method = "handleDamageEvent", at = @At(value = "INVOKE", target = ENSURE_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void milo$syncDamage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
		if (EffectSync.defer(packet.entityId(), () -> self().handleDamageEvent(packet))) {
			ci.cancel();
		}
	}

	@Inject(method = "handleBlockEvent", at = @At(value = "INVOKE", target = ENSURE_THREAD, shift = At.Shift.AFTER))
	private void milo$lidConfirmed(ClientboundBlockEventPacket packet, CallbackInfo ci) {
		ContainerPreview.onServerBlockEvent(packet.getPos(), packet.getB0());
	}

	private ClientPacketListener self() {
		return (ClientPacketListener) (Object) this;
	}
}
