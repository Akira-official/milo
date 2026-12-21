package dev.milo.config;

import dev.milo.core.Milo;
import dev.milo.hud.HudPositionScreen;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** The in-game settings screen. Only loaded when Cloth Config is installed. */
public final class MiloConfigScreen {
	private MiloConfigScreen() {
	}

	public static Screen create(@Nullable Screen parent) {
		MiloConfig config = Milo.config();
		MiloConfig defaults = new MiloConfig();
		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.translatable("milo.config.title"))
				.setSavingRunnable(Milo::saveConfig);
		Entries e = new Entries(builder.entryBuilder());

		ConfigCategory block = builder.getOrCreateCategory(Component.translatable("milo.config.blockRevert"));
		block.addEntry(e.toggle("blockRevert.enabled", config.blockRevert.enabled, defaults.blockRevert.enabled, v -> config.blockRevert.enabled = v));
		block.addEntry(e.slider("blockRevert.durationMs", config.blockRevert.durationMs, defaults.blockRevert.durationMs, 50, 400, "ms", v -> config.blockRevert.durationMs = v));

		MiloConfig.EntityBuffer eb = config.entityBuffer;
		MiloConfig.EntityBuffer ebd = defaults.entityBuffer;
		ConfigCategory entity = builder.getOrCreateCategory(Component.translatable("milo.config.entityBuffer"));
		entity.addEntry(e.toggle("entityBuffer.enabled", eb.enabled, ebd.enabled, v -> eb.enabled = v));
		entity.addEntry(e.toggle("entityBuffer.adaptive", eb.adaptive, ebd.adaptive, v -> eb.adaptive = v));
		entity.addEntry(e.slider("entityBuffer.bufferMs", eb.bufferMs, ebd.bufferMs, 50, 100, "ms", v -> eb.bufferMs = v));
		entity.addEntry(e.toggle("entityBuffer.alwaysOn", eb.alwaysOn, ebd.alwaysOn, v -> eb.alwaysOn = v));
		entity.addEntry(e.toggle("entityBuffer.players", eb.players, ebd.players, v -> eb.players = v));
		entity.addEntry(e.toggle("entityBuffer.mobs", eb.mobs, ebd.mobs, v -> eb.mobs = v));
		entity.addEntry(e.toggle("entityBuffer.projectiles", eb.projectiles, ebd.projectiles, v -> eb.projectiles = v));
		entity.addEntry(e.slider("entityBuffer.extrapolationMs", eb.extrapolationMs, ebd.extrapolationMs, 0, 250, "ms", v -> eb.extrapolationMs = v));
		entity.addEntry(e.number("entityBuffer.maxExtrapolationBlocks", eb.maxExtrapolationBlocks, ebd.maxExtrapolationBlocks, 0.0, 1.0, v -> eb.maxExtrapolationBlocks = v));
		entity.addEntry(e.number("entityBuffer.maxOffsetBlocks", eb.maxOffsetBlocks, ebd.maxOffsetBlocks, 0.5, 5.0, v -> eb.maxOffsetBlocks = v));
		entity.addEntry(e.toggle("entityBuffer.syncEffects", eb.syncEffects, ebd.syncEffects, v -> eb.syncEffects = v));
		entity.addEntry(e.toggle("entityBuffer.steadyPrediction", eb.steadyPrediction, ebd.steadyPrediction, v -> eb.steadyPrediction = v));

		ConfigCategory container = builder.getOrCreateCategory(Component.translatable("milo.config.containerFeedback"));
		container.addEntry(e.toggle("containerFeedback.enabled", config.containerFeedback.enabled, defaults.containerFeedback.enabled, v -> config.containerFeedback.enabled = v));
		container.addEntry(e.slider("containerFeedback.fadeMs", config.containerFeedback.fadeMs, defaults.containerFeedback.fadeMs, 100, 1000, "ms", v -> config.containerFeedback.fadeMs = v));

		MiloConfig.VisualClock vc = config.visualClock;
		MiloConfig.VisualClock vcd = defaults.visualClock;
		ConfigCategory clock = builder.getOrCreateCategory(Component.translatable("milo.config.visualClock"));
		clock.addEntry(e.toggle("visualClock.enabled", vc.enabled, vcd.enabled, v -> vc.enabled = v));
		clock.addEntry(e.toggle("visualClock.cloudsAndEffects", vc.cloudsAndEffects, vcd.cloudsAndEffects, v -> vc.cloudsAndEffects = v));
		clock.addEntry(e.toggle("visualClock.sky", vc.sky, vcd.sky, v -> vc.sky = v));
		clock.addEntry(e.slider("visualClock.skyMaxDriftSeconds", vc.skyMaxDriftSeconds, vcd.skyMaxDriftSeconds, 0, 120, "s", v -> vc.skyMaxDriftSeconds = v));
		clock.addEntry(e.toggle("visualClock.mobLimbs", vc.mobLimbs, vcd.mobLimbs, v -> vc.mobLimbs = v));

		MiloConfig.HitFeedback hf = config.hitFeedback;
		MiloConfig.HitFeedback hfd = defaults.hitFeedback;
		ConfigCategory hit = builder.getOrCreateCategory(Component.translatable("milo.config.hitFeedback"));
		hit.addEntry(e.toggle("hitFeedback.enabled", hf.enabled, hfd.enabled, v -> hf.enabled = v));
		hit.addEntry(e.toggle("hitFeedback.sound", hf.sound, hfd.sound, v -> hf.sound = v));
		hit.addEntry(e.toggle("hitFeedback.flash", hf.flash, hfd.flash, v -> hf.flash = v));
		hit.addEntry(e.toggle("hitFeedback.critParticles", hf.critParticles, hfd.critParticles, v -> hf.critParticles = v));

		ConfigCategory instant = builder.getOrCreateCategory(Component.translatable("milo.config.instant"));
		instant.addEntry(e.toggle("instant.projectiles", config.instant.projectiles, defaults.instant.projectiles, v -> config.instant.projectiles = v));
		instant.addEntry(e.toggle("instant.containers", config.instant.containers, defaults.instant.containers, v -> config.instant.containers = v));
		instant.addEntry(e.toggle("instant.blockDrops", config.instant.blockDrops, defaults.instant.blockDrops, v -> config.instant.blockDrops = v));
		instant.addEntry(e.toggle("instant.itemToss", config.instant.itemToss, defaults.instant.itemToss, v -> config.instant.itemToss = v));
		instant.addEntry(e.toggle("instant.levers", config.instant.levers, defaults.instant.levers, v -> config.instant.levers = v));
		instant.addEntry(e.toggle("instant.food", config.instant.food, defaults.instant.food, v -> config.instant.food = v));

		ConfigCategory camera = builder.getOrCreateCategory(Component.translatable("milo.config.rubberBand"));
		camera.addEntry(e.toggle("rubberBand.enabled", config.rubberBand.enabled, defaults.rubberBand.enabled, v -> config.rubberBand.enabled = v));
		camera.addEntry(e.slider("rubberBand.durationMs", config.rubberBand.durationMs, defaults.rubberBand.durationMs, 50, 300, "ms", v -> config.rubberBand.durationMs = v));
		camera.addEntry(e.number("rubberBand.maxBlocks", config.rubberBand.maxBlocks, defaults.rubberBand.maxBlocks, 1.0, 8.0, v -> config.rubberBand.maxBlocks = v));

		ConfigCategory hud = builder.getOrCreateCategory(Component.translatable("milo.config.hud"));
		hud.addEntry(e.toggle("hud.enabled", config.hud.enabled, defaults.hud.enabled, v -> config.hud.enabled = v));
		hud.addEntry(e.toggle("hud.graph", config.hud.graph, defaults.hud.graph, v -> config.hud.graph = v));
		hud.addEntry(e.toggle("hud.lagIndicator", config.hud.lagIndicator, defaults.hud.lagIndicator, v -> config.hud.lagIndicator = v));
		hud.addEntry(e.toggle("hud.background", config.hud.background, defaults.hud.background, v -> config.hud.background = v));
		hud.addEntry(e.toggle("hud.move", false, false, v -> {
			if (v) {
				Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(new HudPositionScreen(null)));
			}
		}));
		hud.addEntry(e.toggle("debug", config.debug, defaults.debug, v -> config.debug = v));
		return builder.build();
	}

	private record Entries(ConfigEntryBuilder b) {
		me.shedaniel.clothconfig2.api.AbstractConfigListEntry<?> toggle(String key, boolean value, boolean def, Consumer<Boolean> save) {
			return b.startBooleanToggle(name(key), value).setDefaultValue(def).setTooltip(tip(key)).setSaveConsumer(save).build();
		}

		me.shedaniel.clothconfig2.api.AbstractConfigListEntry<?> slider(String key, int value, int def, int min, int max, String unit, Consumer<Integer> save) {
			return b.startIntSlider(name(key), value, min, max).setDefaultValue(def).setTooltip(tip(key))
					.setTextGetter(v -> Component.literal(v + " " + unit)).setSaveConsumer(save).build();
		}

		me.shedaniel.clothconfig2.api.AbstractConfigListEntry<?> number(String key, double value, double def, double min, double max, Consumer<Double> save) {
			return b.startDoubleField(name(key), value).setDefaultValue(def).setMin(min).setMax(max).setTooltip(tip(key)).setSaveConsumer(save).build();
		}

		private static Component name(String key) {
			return Component.translatable("milo.config." + key);
		}

		private static Component tip(String key) {
			return Component.translatable("milo.config." + key + ".tooltip");
		}
	}
}
