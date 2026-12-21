package dev.milo.core;

import dev.milo.config.MiloConfig;

import java.util.function.Predicate;

/**
 * One independently switchable part of the mod. A feature that throws is switched off for the rest of the
 * session, so a bug in one of them can never take the game or the other features down.
 */
public enum Feature {
	BLOCK_REVERT(c -> c.blockRevert.enabled),
	ENTITY_BUFFER(c -> c.entityBuffer.enabled),
	CONTAINER_FEEDBACK(c -> c.containerFeedback.enabled),
	VISUAL_CLOCK(c -> c.visualClock.enabled),
	HIT_FEEDBACK(c -> c.hitFeedback.enabled),
	RUBBER_BAND(c -> c.rubberBand.enabled),
	INSTANT_PROJECTILES(c -> c.instant.projectiles),
	INSTANT_CONTAINERS(c -> c.instant.containers),
	INSTANT_DROPS(c -> c.instant.blockDrops),
	INSTANT_TOSS(c -> c.instant.itemToss),
	INSTANT_LEVERS(c -> c.instant.levers),
	INSTANT_FOOD(c -> c.instant.food),
	SYNC_EFFECTS(c -> c.entityBuffer.enabled && c.entityBuffer.syncEffects),
	STEADY_PREDICTION(c -> c.entityBuffer.enabled && c.entityBuffer.steadyPrediction),
	HUD(c -> c.hud.enabled),
	LAG_INDICATOR(c -> c.hud.lagIndicator);

	private final Predicate<MiloConfig> setting;
	private volatile boolean enabled;
	private volatile boolean failed;

	Feature(Predicate<MiloConfig> setting) {
		this.setting = setting;
	}

	public boolean active() {
		return enabled && !failed;
	}

	public boolean hasFailed() {
		return failed;
	}

	public void fail(Throwable cause) {
		if (!failed) {
			failed = true;
			Milo.LOGGER.error("Feature {} failed and is disabled until the game restarts", this, cause);
		}
	}

	static void apply(MiloConfig config) {
		for (Feature feature : values()) {
			feature.enabled = feature.setting.test(config);
		}
	}
}
