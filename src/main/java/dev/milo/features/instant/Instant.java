package dev.milo.features.instant;

import dev.milo.core.Milo;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** What the instant features share: the expected reply time and sounds played early. */
public final class Instant {
	public static final SoundEchoes ECHOES = new SoundEchoes();
	private static final long ECHO_WINDOW_EXTRA_NANOS = 1_000_000_000L;

	private Instant() {
	}

	/**
	 * How long to wait for the server's answer to an action: a round trip, two server ticks (at the measured rate)
	 * and a margin, within reason.
	 */
	public static long replyNanos() {
		double ping = Milo.CONNECTION.hasPing() ? Milo.CONNECTION.pingMs() : 150.0;
		double tps = Milo.CONNECTION.clock.hasTps() ? Math.max(1.0, Milo.CONNECTION.clock.tps(System.nanoTime())) : 20.0;
		double ms = ping * 1.5 + 2000.0 / tps + 200.0;
		return (long) (Math.clamp(ms, 300.0, 2500.0) * 1_000_000L);
	}

	/** Plays a sound now and skips the server's copy of it if that arrives in time. */
	public static void playEarly(SoundEvent sound, SoundSource source, double x, double y, double z, float volume, float pitch, double matchRadius) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}
		minecraft.level.playLocalSound(x, y, z, sound, source, volume, pitch, false);
		ECHOES.expect(sound, x, y, z, matchRadius, System.nanoTime() + replyNanos() + ECHO_WINDOW_EXTRA_NANOS);
	}

	public static void playEarly(Holder<SoundEvent> sound, SoundSource source, double x, double y, double z, float volume, float pitch, double matchRadius) {
		playEarly(sound.value(), source, x, y, z, volume, pitch, matchRadius);
	}

	/** True if this sound from the server was already played early. */
	public static boolean consumeEcho(SoundEvent sound, double x, double y, double z) {
		return ECHOES.consume(sound, x, y, z, System.nanoTime());
	}

	public static void clear() {
		ECHOES.clear();
		Ghosts.clear();
		ItemGhosts.clear();
		ContainerPreview.clear();
		FoodPreview.clear();
		EffectSync.clear();
	}
}
