package dev.milo.features.hit;

import dev.milo.config.MiloConfig;
import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import dev.milo.mixin.PlayerInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Plays the attack sound, crit particles and red flash the moment the player attacks, instead of one round trip
 * later. The attack itself is untouched: vanilla sends exactly the same packet, and damage and knockback come
 * from the server alone. The server's copies of the sound and particles are skipped so nothing plays twice.
 */
public final class HitFeedback {
	private static final long SOUND_MEMORY_NANOS = 2_000_000_000L;
	private static final double SOUND_MATCH_DISTANCE_SQ = 4.0 * 4.0;

	/** Attached to every living entity by mixin. */
	public interface Flash {
		long milo$flashUntil();

		void milo$setFlashUntil(long nanos);
	}

	private static @Nullable LivingEntity pending;
	private static long pendingUntil;
	private static boolean pendingCrit;
	private static final SoundEvent[] SOUNDS = new SoundEvent[2];
	private static long soundsUntil;

	private HitFeedback() {
	}

	/** Called just before vanilla resolves the attack locally, while the attack strength is still charged. */
	public static void onAttack(LocalPlayer player, Entity target) {
		if (!(target instanceof LivingEntity living) || !living.isAlive() || living.hurtTime > 0
				|| target instanceof ArmorStand || player.isSpectator() || !target.isAttackable()
				|| target instanceof Player other && (other.isCreative() || other.isSpectator() || !player.canHarmPlayer(other))) {
			return; // the server would not hurt it, or vanilla already shows it
		}
		MiloConfig.HitFeedback config = Milo.config().hitFeedback;
		PlayerInvoker invoker = (PlayerInvoker) player;
		boolean full = player.getAttackStrengthScale(0.5F) > 0.9F;
		boolean knockback = player.isSprinting() && full;
		boolean crit = full && invoker.milo$canCriticalAttack(target);
		boolean sweep = invoker.milo$isSweepAttack(full, crit, knockback);

		long now = System.nanoTime();
		long window = expectedReplyNanos();
		pending = living;
		pendingUntil = now + window;
		pendingCrit = crit && config.critParticles && !(target instanceof RemotePlayer);

		if (config.sound) {
			SOUNDS[0] = knockback ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : null;
			SOUNDS[1] = crit ? SoundEvents.PLAYER_ATTACK_CRIT : sweep ? SoundEvents.PLAYER_ATTACK_SWEEP
					: full ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK;
			soundsUntil = now + SOUND_MEMORY_NANOS;
			for (SoundEvent sound : SOUNDS) {
				if (sound != null) {
					player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, player.getSoundSource(), 1.0F, 1.0F, false);
				}
			}
		}
		if (pendingCrit) {
			Minecraft.getInstance().particleEngine.createTrackingEmitter(target, ParticleTypes.CRIT);
		}
		if (config.flash) {
			((Flash) living).milo$setFlashUntil(now + window);
		}
		PredictionLog.made(Feature.HIT_FEEDBACK);
	}

	/** How long to keep showing the hit while waiting for the server: one round trip and a server tick, within reason. */
	private static long expectedReplyNanos() {
		double ping = Milo.CONNECTION.hasPing() ? Milo.CONNECTION.pingMs() : 150.0;
		return (long) (Math.clamp(ping * 1.5 + 100.0, 250.0, 1000.0) * 1_000_000L);
	}

	public static boolean showsFlash(LivingEntity entity) {
		long until = ((Flash) entity).milo$flashUntil();
		return until != 0L && System.nanoTime() < until;
	}

	/** The server confirmed the hit. From here on its own hurt animation is shown. */
	public static void onDamageEvent(LivingEntity entity) {
		((Flash) entity).milo$setFlashUntil(0L);
		if (entity == pending) {
			pending = null;
		}
	}

	public static void tick() {
		if (pending != null && System.nanoTime() > pendingUntil) {
			PredictionLog.rejected(Feature.HIT_FEEDBACK, "no damage confirmed for", pending);
			((Flash) pending).milo$setFlashUntil(0L);
			pending = null;
		}
	}

	/** True if this sound from the server was already played locally. */
	public static boolean consumeServerSound(Holder<SoundEvent> sound, SoundSource source, double x, double y, double z) {
		if (source != SoundSource.PLAYERS || System.nanoTime() > soundsUntil) {
			return false;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.distanceToSqr(x, y, z) > SOUND_MATCH_DISTANCE_SQ) {
			return false;
		}
		for (int i = 0; i < SOUNDS.length; i++) {
			if (SOUNDS[i] != null && sound.value() == SOUNDS[i]) {
				SOUNDS[i] = null;
				return true;
			}
		}
		return false;
	}

	/** True if these crit particles from the server were already shown locally. */
	public static boolean consumeServerCrit(Entity entity) {
		if (pendingCrit && entity == pending) {
			pendingCrit = false;
			return true;
		}
		return false;
	}

	public static void clear() {
		pending = null;
		pendingCrit = false;
		SOUNDS[0] = SOUNDS[1] = null;
	}
}
