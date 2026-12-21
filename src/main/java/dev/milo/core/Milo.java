package dev.milo.core;

import dev.milo.config.MiloConfig;
import dev.milo.features.block.BlockRevert;
import dev.milo.features.camera.CameraSmoothing;
import dev.milo.features.entity.EntityBuffer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import dev.milo.features.hit.HitFeedback;
import dev.milo.hud.ConnectionHud;
import dev.milo.hud.LagIndicator;
import dev.milo.features.instant.ContainerPreview;
import dev.milo.features.instant.FoodPreview;
import dev.milo.features.instant.Ghosts;
import dev.milo.features.instant.Instant;
import dev.milo.features.instant.ItemGhosts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import dev.milo.hud.HudPositionScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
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
		LagIndicator.register();
		ContainerPreview.register();
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			try {
				Ghosts.onEntityLoad(entity);
			} catch (Throwable t) {
				Feature.INSTANT_PROJECTILES.fail(t);
			}
			try {
				ItemGhosts.onEntityLoad(entity);
			} catch (Throwable t) {
				Feature.INSTANT_DROPS.fail(t);
			}
		});
		KeyMapping moveHud = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.milo.move_hud", InputConstants.UNKNOWN.getValue(),
				KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "milo"))));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (moveHud.consumeClick()) {
				client.gui.setScreen(new HudPositionScreen(client.gui.screen()));
			}
		});
		ClientPlayConnectionEvents.INIT.register((listener, client) -> {
			CONNECTION.reset();
			EntityBuffer.reset();
			HitFeedback.clear();
			CameraSmoothing.clear();
			ConnectionHud.reset();
			LagIndicator.reset();
			Instant.clear();
			BlockRevert.releaseAll();
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(BlockRevert::collectSubmits);
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			CONNECTION.clock.setTargetTps(level.tickRateManager().tickrate());
			HitFeedback.tick();
			PredictionLog.tick();
			ConnectionHud.tick();
			LagIndicator.tick();
			tickInstant(level);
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

	private static void tickInstant(net.minecraft.client.multiplayer.ClientLevel level) {
		Ghosts.tick();
		try {
			ItemGhosts.tick();
		} catch (Throwable t) {
			Feature.INSTANT_DROPS.fail(t);
		}
		if (Feature.INSTANT_CONTAINERS.active() || ContainerPreview.showing()) {
			try {
				ContainerPreview.tick();
			} catch (Throwable t) {
				Feature.INSTANT_CONTAINERS.fail(t);
				ContainerPreview.clear();
			}
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && Feature.INSTANT_FOOD.active()) {
			try {
				FoodPreview.tick(player);
			} catch (Throwable t) {
				Feature.INSTANT_FOOD.fail(t);
			}
		}
	}
}
