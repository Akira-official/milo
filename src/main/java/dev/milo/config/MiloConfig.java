package dev.milo.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Plain data, stored as {@code config/milo.json}. */
public final class MiloConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public BlockRevert blockRevert = new BlockRevert();
	public EntityBuffer entityBuffer = new EntityBuffer();
	public ContainerFeedback containerFeedback = new ContainerFeedback();
	public VisualClock visualClock = new VisualClock();
	public HitFeedback hitFeedback = new HitFeedback();
	public RubberBand rubberBand = new RubberBand();
	public Instant instant = new Instant();
	public Hud hud = new Hud();
	/** Logs predictions made and rejected. */
	public boolean debug = false;

	public static final class BlockRevert {
		public boolean enabled = true;
		public int durationMs = 150;
	}

	public static final class EntityBuffer {
		public boolean enabled = true;
		/** Size the buffer from measured jitter, between 50 and 100 ms. Off: always {@link #bufferMs}. */
		public boolean adaptive = true;
		public int bufferMs = 75;
		/** When false, the buffer only engages while the connection or server is actually uneven. */
		public boolean alwaysOn = false;
		public boolean players = true;
		public boolean mobs = true;
		public boolean projectiles = true;
		public int extrapolationMs = 150;
		public double maxExtrapolationBlocks = 0.5;
		/** Largest allowed distance between where an entity is drawn and its real hitbox. */
		public double maxOffsetBlocks = 3.0;
		/** Delays swings, hurt flashes and entity sounds by the same buffer, so they line up with the smoothed motion. */
		public boolean syncEffects = true;
		/** Lets entities moving in a steady straight line keep going briefly when an update is late, so the buffer can be smaller. */
		public boolean steadyPrediction = true;
	}

	public static final class ContainerFeedback {
		public boolean enabled = true;
		public int fadeMs = 400;
	}

	public static final class VisualClock {
		public boolean enabled = true;
		public boolean cloudsAndEffects = true;
		public boolean sky = true;
		/** How far the drawn sky may run ahead of the server's time of day. */
		public int skyMaxDriftSeconds = 30;
		public boolean mobLimbs = true;
	}

	public static final class HitFeedback {
		public boolean enabled = true;
		public boolean sound = true;
		public boolean flash = true;
		public boolean critParticles = true;
	}

	/** Shows the result of the player's own actions at once, then hands over to what the server sends. */
	public static final class Instant {
		/** Arrows, tridents, snowballs, eggs, ender pearls, potions and bottles o' enchanting fly the moment they are thrown. */
		public boolean projectiles = true;
		/** Chests, barrels, ender chests and shulker boxes show their screen and lid the moment they are clicked. */
		public boolean containers = true;
		/** A broken block shows its drop at once, once the server has shown what that block drops. */
		public boolean blockDrops = true;
		/** An item dropped with the drop key flies at once. */
		public boolean itemToss = true;
		/** Levers flip and click at once, as doors and buttons already do in vanilla. */
		public boolean levers = true;
		/** The hunger bar fills the moment eating finishes. */
		public boolean food = true;
	}

	public static final class RubberBand {
		public boolean enabled = true;
		/** How long the camera takes to follow a server correction. */
		public int durationMs = 120;
		/** Longer corrections are real teleports and are shown at once. */
		public double maxBlocks = 4.0;
	}

	public static final class Hud {
		public boolean enabled = true;
		/** A 30-second history of ping and TPS under the numbers. */
		public boolean graph = true;
		/** A small notice at the top of the screen while the server is lagging or the connection stalls. Works with the HUD off. */
		public boolean lagIndicator = true;
		/** Position as a fraction of the free screen space, so it survives resizing. */
		public double x = 0.0;
		public double y = 0.0;
		public boolean background = true;
	}

	/** Never throws: an unreadable file is kept as a backup and defaults are used. */
	public static MiloConfig load(Path file, Logger logger) {
		MiloConfig config = null;
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				config = GSON.fromJson(reader, MiloConfig.class);
			} catch (IOException | JsonParseException e) {
				logger.error("Could not read {}, using defaults", file, e);
				try {
					Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException backupFailure) {
					logger.error("Could not back up {}", file, backupFailure);
					return new MiloConfig().sanitize();
				}
			}
		}
		if (config == null) {
			config = new MiloConfig();
		}
		config.sanitize();
		config.save(file, logger);
		return config;
	}

	public void save(Path file, Logger logger) {
		try {
			Files.createDirectories(file.toAbsolutePath().getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, GSON.toJson(this));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
		}
	}

	/** Restores missing sections and forces hand-edited values into their valid ranges. */
	public MiloConfig sanitize() {
		if (blockRevert == null) blockRevert = new BlockRevert();
		if (entityBuffer == null) entityBuffer = new EntityBuffer();
		if (containerFeedback == null) containerFeedback = new ContainerFeedback();
		if (visualClock == null) visualClock = new VisualClock();
		if (hitFeedback == null) hitFeedback = new HitFeedback();
		if (rubberBand == null) rubberBand = new RubberBand();
		if (instant == null) instant = new Instant();
		if (hud == null) hud = new Hud();

		blockRevert.durationMs = Math.clamp(blockRevert.durationMs, 50, 400);
		entityBuffer.bufferMs = Math.clamp(entityBuffer.bufferMs, 50, 100);
		entityBuffer.extrapolationMs = Math.clamp(entityBuffer.extrapolationMs, 0, 250);
		entityBuffer.maxExtrapolationBlocks = clamp(entityBuffer.maxExtrapolationBlocks, 0.0, 1.0, 0.5);
		entityBuffer.maxOffsetBlocks = clamp(entityBuffer.maxOffsetBlocks, 0.5, 5.0, 3.0);
		containerFeedback.fadeMs = Math.clamp(containerFeedback.fadeMs, 100, 1000);
		visualClock.skyMaxDriftSeconds = Math.clamp(visualClock.skyMaxDriftSeconds, 0, 120);
		rubberBand.durationMs = Math.clamp(rubberBand.durationMs, 50, 300);
		rubberBand.maxBlocks = clamp(rubberBand.maxBlocks, 1.0, 8.0, 4.0);
		hud.x = clamp(hud.x, 0.0, 1.0, 0.0);
		hud.y = clamp(hud.y, 0.0, 1.0, 0.0);
		return this;
	}

	private static double clamp(double value, double min, double max, double fallback) {
		return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
	}
}
