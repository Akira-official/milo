package dev.milo.rig;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Unmodified server plus a scripted scene, a tick-time sleep and a latency proxy. Milo is not loaded here. */
public final class RigServer implements DedicatedServerModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("MiloRig");
	private static final double WALK_SPEED = 0.2;
	private static final List<String> PACKETS = Collections.synchronizedList(new ArrayList<>());

	private final LagProxy proxy = new LagProxy();
	private ServerPlayer player;
	private Mob walker;
	private Mob target;
	private long joinedAt;
	private long tickStart;
	private final long startedAt = System.nanoTime();
	private int walkTicks;
	private Phase phase;
	private boolean opened;

	@Override
	public void onInitializeServer() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			try {
				proxy.start(25599, server.getPort());
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			LOGGER.info("RIG READY");
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> join(server, handler.player));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			player = null;
			write();
			server.halt(false);
		});
		ServerTickEvents.START_SERVER_TICK.register(server -> tickStart = System.nanoTime());
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
		// The server refuses every block change, so the client's predictions are all wrong.
		PlayerBlockBreakEvents.BEFORE.register((level, p, pos, state, entity) -> false);
		UseBlockCallback.EVENT.register((p, level, hand, hit) -> level.isClientSide() ? InteractionResult.PASS : InteractionResult.FAIL);
	}

	private void join(MinecraftServer server, ServerPlayer joined) {
		player = joined;
		joinedAt = System.nanoTime();
		ServerLevel level = joined.level();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set 11000");
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "kill @e[type=!player]");
		joined.setGameMode(GameType.CREATIVE);
		joined.getInventory().clearContent();
		joined.getInventory().setItem(0, new ItemStack(Items.STONE, 64));
		joined.teleportTo(level, 0.5, -60, 0.5, Set.of(), 0.0F, 10.0F, true);
		for (int x = -12; x <= 12; x++) {
			level.setBlockAndUpdate(new BlockPos(x, -60, 14), Blocks.SMOOTH_STONE.defaultBlockState());
		}
		level.setBlockAndUpdate(new BlockPos(0, -59, 3), Blocks.GOLD_BLOCK.defaultBlockState());
		walker = EntityTypes.PIG.spawn(level, new BlockPos(-8, -60, 10), EntitySpawnReason.COMMAND);
		walker.setNoAi(true);
		target = EntityTypes.COW.spawn(level, new BlockPos(2, -60, 2), EntitySpawnReason.COMMAND);
		target.setNoAi(true);
	}

	private void tick(MinecraftServer server) {
		if (player == null) {
			if (System.nanoTime() - startedAt > 240_000_000_000L) {
				LOGGER.error("RIG nobody joined, giving up");
				server.halt(false);
			}
			return;
		}
		double seconds = (System.nanoTime() - joinedAt) / 1.0e9;
		Phase current = Phase.at(seconds);
		if (current != phase) {
			phase = current;
			LOGGER.info("RIG PHASE {}", phase);
		}
		proxy.delayMs = phase.delayMs;
		proxy.jitterMs = phase.jitterMs;

		// Back and forth along x at a constant speed per server tick.
		int leg = walkTicks++ % 160;
		double x = leg < 80 ? -8 + leg * WALK_SPEED : 8 - (leg - 80) * WALK_SPEED;
		walker.setPos(x, -60, 10);

		if (phase == Phase.ACTIONS && seconds > 88 && !opened) {
			opened = true;
			openStubbornChest();
		}
		long budget = 1_000_000_000L / phase.tps;
		if (phase.tps < 20) {
			long left = budget - (System.nanoTime() - tickStart);
			if (left > 0) {
				try {
					Thread.sleep(left / 1_000_000L);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
		}
	}

	/** A chest that never lets anything out, as a protection plugin would. */
	private void openStubbornChest() {
		SimpleContainer contents = new SimpleContainer(27);
		contents.setItem(13, new ItemStack(Items.DIAMOND, 5));
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x3, id, inventory, contents, 3) {
			@Override
			public void clicked(int slot, int button, ContainerInput input, Player clicker) {
				sendAllDataToRemote();
			}
		}, Component.literal("Rig chest")));
	}

	public static void record(Packet<?> packet) {
		PACKETS.add(describe(packet));
	}

	private static String describe(Packet<?> packet) {
		StringBuilder text = new StringBuilder(packet.type().id().toString());
		for (Class<?> c = packet.getClass(); c != Object.class && c != null; c = c.getSuperclass()) {
			for (Field field : c.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				try {
					field.setAccessible(true);
					text.append(' ').append(field.getName()).append('=').append(field.get(packet));
				} catch (ReflectiveOperationException | RuntimeException e) {
					text.append(' ').append(field.getName()).append("=?");
				}
			}
		}
		return text.toString();
	}

	private static void write() {
		try {
			synchronized (PACKETS) {
				Files.write(Path.of("packets.txt"), PACKETS);
			}
		} catch (IOException e) {
			LOGGER.error("Could not write packets", e);
		}
	}
}
