package dev.milo.rig;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Performs the scripted actions and writes down what is actually about to be drawn each frame. */
public final class RigClient implements ClientModInitializer {
	private static final Path OUT = Path.of("results", System.getProperty("rig.label", "milo"));

	private final List<String> frames = new ArrayList<>();
	private final List<String> events = new ArrayList<>();
	private long joinedAt;
	private int step;
	private int burst;
	private String burstName;
	private long lastFrame;
	private int idleTicks;
	private boolean finished;

	@Override
	public void onInitializeClient() {
		if (Boolean.getBoolean("rig.manual")) {
			return; // play mode: you drive the client yourself
		}
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			joinedAt = System.nanoTime();
			client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
			client.options.pauseOnLostFocus = false;
			client.options.enableVsync().set(false);
			// With a crowd, run uncapped so the frame time shows the real cost.
			client.options.framerateLimit().set(System.getenv("RIG_CROWD") != null ? 260 : 120);
			client.options.renderDistance().set(6);
			client.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
			client.getTutorial().setStep(TutorialSteps.NONE);
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		LevelExtractionEvents.END_EXTRACTION.register(this::frame);
	}

	private double seconds() {
		return (System.nanoTime() - joinedAt) / 1.0e9;
	}

	private void frame(LevelExtractionContext context) {
		if (joinedAt == 0) {
			return;
		}
		long now = System.nanoTime();
		double x = Double.NaN;
		float limb = Float.NaN;
		boolean red = false;
		for (EntityRenderState state : context.levelState().entityRenderStates) {
			if (state.entityType == EntityTypes.PIG && state instanceof LivingEntityRenderState living) {
				x = state.x;
				limb = living.walkAnimationPos;
			} else if (state.entityType == EntityTypes.COW && state instanceof LivingEntityRenderState living) {
				red = living.hasRedOverlay;
			}
		}
		double time = (now - joinedAt) / 1.0e9;
		frames.add(String.format(java.util.Locale.ROOT, "%.6f,%s,%.5f,%.4f,%.5f,%.5f,%b,%.3f", time, Phase.at(time), x, limb,
				context.levelState().gameTime + context.levelState().worldPartialTicks,
				context.levelState().skyRenderState.sunAngle, red, (now - lastFrame) / 1.0e6));
		lastFrame = now;
		if (burst > 0) {
			burst--;
			screenshot(burstName + "-" + (9 - burst));
		}
	}

	private void screenshot(String name) {
		Minecraft client = Minecraft.getInstance();
		Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
			try (image) {
				Files.createDirectories(OUT);
				image.writeToFile(OUT.resolve(name + ".png"));
			} catch (IOException e) {
				RigServer.LOGGER.error("Screenshot failed", e);
			}
		});
	}

	private void event(String name) {
		events.add(String.format(java.util.Locale.ROOT, "%.6f,%s", seconds(), name));
		RigServer.LOGGER.info("RIG EVENT {}", name);
	}

	private void tick(Minecraft client) {
		if (joinedAt == 0 && !finished && ++idleTicks > 1200) {
			RigServer.LOGGER.error("RIG never joined, giving up");
			finished = true;
			client.stop();
		}
		if (joinedAt == 0 || client.player == null || client.level == null) {
			return;
		}
		double time = seconds();
		BlockPos gold = new BlockPos(0, -59, 3);
		switch (step) {
			case 0 -> {
				if (time > 40) { screenshot("low-tps"); step++; }
			}
			case 1 -> {
				if (time > 82) {
					event("break");
					client.gameMode.startDestroyBlock(gold, Direction.NORTH);
					step++;
				}
			}
			case 2 -> {
				if (client.level.getBlockState(gold).isAir()) { event("break-predicted"); step++; }
			}
			case 3 -> {
				if (!client.level.getBlockState(gold).isAir()) { event("break-reverted"); burst("break", 9); step++; }
			}
			case 4 -> {
				if (time > 84.5) {
					event("place");
					client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
							new BlockHitResult(new Vec3(0.5, -58, 3.5), Direction.UP, gold, false));
					step++;
				}
			}
			case 5 -> {
				if (!client.level.getBlockState(gold.above()).isAir()) { event("place-predicted"); step++; }
			}
			case 6 -> {
				if (client.level.getBlockState(gold.above()).isAir()) { event("place-reverted"); burst("place", 9); step++; }
			}
			case 7 -> {
				if (time > 86.5) {
					for (Entity entity : client.level.entitiesForRendering()) {
						if (entity.getType() == EntityTypes.COW) {
							event("attack");
							client.gameMode.attack(client.player, entity);
							break;
						}
					}
					step++;
				}
			}
			case 8 -> {
				if (client.gui.screen() instanceof AbstractContainerScreen<?> && time > 90) {
					event("click");
					client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 13, 0, ContainerInput.PICKUP, client.player);
					event(client.player.containerMenu.getSlot(13).getItem().isEmpty() ? "click-predicted" : "click-not-predicted");
					step++;
				}
			}
			case 9 -> {
				if (!client.player.containerMenu.getSlot(13).getItem().isEmpty()) { event("click-reverted"); burst("click", 9); step++; }
			}
			case 10 -> {
				if (time > 94) { client.player.closeContainer(); openSettings(client); step++; }
			}
			case 11 -> {
				if (time > 95) { screenshot("settings"); step++; }
			}
			default -> {
				if (time > 96) {
					write();
					client.stop();
					joinedAt = 0;
					finished = true;
				}
			}
		}
	}

	/** Opens Milo's settings screen if Milo and Cloth Config are both loaded, by reflection: the rig never links to Milo. */
	private static void openSettings(Minecraft client) {
		try {
			Class<?> screen = Class.forName("dev.milo.config.MiloConfigScreen");
			Object created = screen.getMethod("create", net.minecraft.client.gui.screens.Screen.class).invoke(null, (Object) null);
			client.gui.setScreen((net.minecraft.client.gui.screens.Screen) created);
			RigServer.LOGGER.info("RIG EVENT settings-opened");
		} catch (ReflectiveOperationException | LinkageError e) {
			RigServer.LOGGER.info("RIG settings screen not available: {}", e.toString());
		}
	}

	private void burst(String name, int count) {
		burstName = name;
		burst = count;
	}

	private void write() {
		try {
			Files.createDirectories(OUT);
			try (PrintWriter writer = new PrintWriter(Files.newBufferedWriter(OUT.resolve("frames.csv")))) {
				writer.println("time,phase,x,limb,gameTime,sun,red,frameMs");
				frames.forEach(writer::println);
			}
			Files.write(OUT.resolve("events.csv"), events);
		} catch (IOException e) {
			RigServer.LOGGER.error("Could not write results", e);
		}
	}
}
