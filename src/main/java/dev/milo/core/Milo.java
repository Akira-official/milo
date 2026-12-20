package dev.milo.core;

import dev.milo.config.MiloConfig;
import dev.milo.features.block.BlockRevert;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import dev.milo.features.hit.HitFeedback;
import dev.milo.hud.ConnectionHud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class Milo implements ClientModInitializer {
	public static final String ID = "milo";
	public static final Logger LOGGER = LoggerFactory.getLogger("Milo");
	public static final ConnectionMonitor CONNECTION = new ConnectionMonitor();

	private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("milo.json");
	private static volatile MiloConfig config = new MiloConfig();

	@Override
	public void onInitializeClient() {
		config = MiloConfig.load(CONFIG_FILE, LOGGER);
		Feature.apply(config);

		ConnectionHud.register();
		ClientPlayConnectionEvents.INIT.register((listener, client) -> {
			CONNECTION.reset();
			HitFeedback.clear();
			BlockRevert.releaseAll();
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(BlockRevert::collectSubmits);
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			CONNECTION.clock.setTargetTps(level.tickRateManager().tickrate());
			HitFeedback.tick();
			PredictionLog.tick();
			ConnectionHud.tick();
		});
	}

	public static MiloConfig config() {
		return config;
	}

	/** Call after editing {@link #config()} in place. */
	public static void saveConfig() {
		config.sanitize();
		config.save(CONFIG_FILE, LOGGER);
		Feature.apply(config);
	}
}
