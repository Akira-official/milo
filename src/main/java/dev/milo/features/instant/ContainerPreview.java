package dev.milo.features.instant;

import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Shows a container's screen and lid the moment it is clicked, before the server opens it.
 *
 * <p>This is only a picture: it is drawn over the game like the HUD, opens no screen and no menu, and takes no
 * input. Until the server's real screen arrives the game keeps running exactly as in vanilla (mouse look,
 * movement, every packet), so the server sees no difference. The real screen then replaces the picture, drawn at
 * the same place with the same texture. If the server never opens it, the picture fades and the lid closes.
 */
public final class ContainerPreview {
	private static final Identifier CHEST_TEXTURE = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
	private static final Identifier SHULKER_TEXTURE = Identifier.withDefaultNamespace("textures/gui/container/shulker_box.png");
	private static final int IMAGE_WIDTH = 176;
	private static final int LABEL_COLOR = -12566464;
	private static final long FADE_NANOS = 150_000_000L;

	private static boolean active;
	private static boolean shulker;
	private static int rows;
	private static Component title = Component.empty();
	private static long deadline;
	private static long fadingSince;
	/** Lids opened early, until the server's own lid event for them arrives. */
	private static final BlockPos[] LIDS = new BlockPos[2];
	private static long lidDeadline;

	private ContainerPreview() {
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Milo.ID, "container_preview"), ContainerPreview::extract);
	}

	/** Called on the client right after vanilla used a block, inside the same prediction. */
	public static void onUse(Level level, Player player, BlockPos pos, BlockState state) {
		Block block = state.getBlock();
		BlockEntity entity = level.getBlockEntity(pos);
		SoundEvent sound;
		BlockPos partnerPos = block instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
				? pos.relative(ChestBlock.getConnectedDirection(state)) : pos;
		// A lid still waiting from an earlier click on another container is put back now.
		BlockPos[] pending = {LIDS[0], LIDS[1]};
		LIDS[0] = LIDS[1] = null;
		for (BlockPos lid : pending) {
			if (lid != null && !lid.equals(pos) && !lid.equals(partnerPos) && level.getBlockEntity(lid) instanceof BlockEntity old) {
				old.triggerEvent(1, 0);
			}
		}
		if (block instanceof ChestBlock && entity instanceof ChestBlockEntity chest) {
			MenuProvider provider = state.getMenuProvider(level, pos);
			if (provider == null) {
				return; // blocked by a cat or a block above, as on the server
			}
			boolean large = state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
					&& level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))) instanceof ChestBlockEntity;
			rows = large ? 6 : 3;
			shulker = false;
			title = provider.getDisplayName();
			sound = SoundEvents.CHEST_OPEN;
			openLid(chest, 0, pos, pending);
			if (large && level.getBlockEntity(partnerPos) instanceof ChestBlockEntity partner) {
				openLid(partner, 1, partnerPos, pending);
			}
		} else if (block instanceof EnderChestBlock && entity instanceof EnderChestBlockEntity enderChest) {
			BlockPos above = pos.above();
			if (level.getBlockState(above).isRedstoneConductor(level, above)) {
				return;
			}
			rows = 3;
			shulker = false;
			title = Component.translatable("container.enderchest");
			sound = SoundEvents.ENDER_CHEST_OPEN;
			if (enderChest.getOpenNess(1.0F) == 0.0F) {
				enderChest.triggerEvent(1, 1);
				LIDS[0] = pos.immutable();
			} else if (pos.equals(pending[0]) || pos.equals(pending[1])) {
				LIDS[0] = pos.immutable();
			}
		} else if (block instanceof BarrelBlock && entity instanceof Nameable barrel) {
			rows = 3;
			shulker = false;
			title = barrel.getDisplayName();
			sound = SoundEvents.BARREL_OPEN;
		} else if (block instanceof ShulkerBoxBlock && entity instanceof ShulkerBoxBlockEntity box) {
			if (!canOpen(state, level, pos, box)) {
				return;
			}
			rows = 3;
			shulker = true;
			title = box.getDisplayName();
			sound = SoundEvents.SHULKER_BOX_OPEN;
			// The shulker lid is left to the server: opening it moves its collision box, which would change how the
			// player moves and so what the server receives.
		} else {
			return;
		}
		long now = System.nanoTime();
		active = true;
		fadingSince = 0L;
		deadline = now + Instant.replyNanos();
		lidDeadline = deadline;
		Vec3 center = Vec3.atCenterOf(pos);
		Instant.playEarly(sound, SoundSource.BLOCKS, center.x, center.y, center.z, 0.5F,
				level.getRandom().nextFloat() * 0.1F + 0.9F, 1.5);
		PredictionLog.made(Feature.INSTANT_CONTAINERS);
	}

	/** Opens a closed lid early. A lid this mod already opened stays tracked, so it is still put back if refused. */
	private static void openLid(ChestBlockEntity chest, int slot, BlockPos pos, BlockPos[] pending) {
		if (chest.getOpenNess(1.0F) == 0.0F) {
			chest.triggerEvent(1, 1);
			LIDS[slot] = pos.immutable();
		} else if (pos.equals(pending[0]) || pos.equals(pending[1])) {
			LIDS[slot] = pos.immutable();
		}
	}

	/** Mirrors the private {@code ShulkerBoxBlock.canOpen}. */
	private static boolean canOpen(BlockState state, Level level, BlockPos pos, ShulkerBoxBlockEntity box) {
		if (box.getAnimationStatus() != ShulkerBoxBlockEntity.AnimationStatus.CLOSED) {
			return true;
		}
		AABB lid = Shulker.getProgressDeltaAabb(1.0F, state.getValue(ShulkerBoxBlock.FACING), 0.0F, 0.5F, Vec3.atBottomCenterOf(pos)).deflate(1.0E-6);
		return level.noCollision(lid);
	}

	/**
	 * The server sent a lid event for this block. From then on the lid is the server's: it is opened and closed
	 * by its events alone. (A server may open some other menu instead of the chest, and then never sends one.)
	 */
	public static void onServerBlockEvent(BlockPos pos, int type) {
		if (type != 1) {
			return;
		}
		for (int i = 0; i < LIDS.length; i++) {
			if (pos.equals(LIDS[i])) {
				LIDS[i] = null;
			}
		}
	}

	/** Called once per client tick. */
	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		long now = System.nanoTime();
		if ((LIDS[0] != null || LIDS[1] != null) && now > lidDeadline) {
			closeLids(minecraft);
		}
		if (!active) {
			return;
		}
		if (minecraft.gui.screen() instanceof AbstractContainerScreen<?>) {
			active = false; // the real screen is open
			return;
		}
		if (fadingSince == 0L && now > deadline) {
			fadingSince = now;
			PredictionLog.rejected(Feature.INSTANT_CONTAINERS, "container did not open", null);
		}
		if (fadingSince != 0L && now - fadingSince > FADE_NANOS) {
			active = false;
		}
	}

	private static void closeLids(Minecraft minecraft) {
		if (minecraft.level == null) {
			return;
		}
		for (int i = 0; i < LIDS.length; i++) {
			if (LIDS[i] != null) {
				BlockEntity entity = minecraft.level.getBlockEntity(LIDS[i]);
				if (entity instanceof ChestBlockEntity || entity instanceof EnderChestBlockEntity) {
					entity.triggerEvent(1, 0);
				}
				LIDS[i] = null;
			}
		}
	}

	/** Whether there is anything left to draw or put back. */
	public static boolean showing() {
		return active || LIDS[0] != null || LIDS[1] != null;
	}

	private static void extract(GuiGraphicsExtractor graphics) {
		if (!active) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui.screen() != null || minecraft.player == null || !Feature.INSTANT_CONTAINERS.active()) {
			return;
		}
		try {
			draw(graphics, minecraft);
		} catch (Throwable t) {
			Feature.INSTANT_CONTAINERS.fail(t);
			active = false;
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Minecraft minecraft) {
		float alpha = fadingSince == 0L ? 1.0F : Math.clamp(1.0F - (System.nanoTime() - fadingSince) / (float) FADE_NANOS, 0.0F, 1.0F);
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int imageHeight = shulker ? 166 : 114 + rows * 18;
		int left = (width - IMAGE_WIDTH) / 2;
		int top = (height - imageHeight) / 2;

		// The same background vanilla draws behind in-game screens.
		graphics.fillGradient(0, 0, width, height, scale(0xC0101010, alpha), scale(0xD0101010, alpha));
		int tint = scale(0xFFFFFFFF, alpha);
		if (shulker) {
			graphics.blit(GuiPipeline.TEXTURED, SHULKER_TEXTURE, left, top, 0.0F, 0.0F, IMAGE_WIDTH, imageHeight, 256, 256, tint);
		} else {
			graphics.blit(GuiPipeline.TEXTURED, CHEST_TEXTURE, left, top, 0.0F, 0.0F, IMAGE_WIDTH, rows * 18 + 17, 256, 256, tint);
			graphics.blit(GuiPipeline.TEXTURED, CHEST_TEXTURE, left, top + rows * 18 + 17, 0.0F, 126.0F, IMAGE_WIDTH, 96, 256, 256, tint);
		}
		if (alpha < 1.0F) {
			return; // fading out: no text or items
		}
		graphics.text(minecraft.font, title, left + 8, top + 6, LABEL_COLOR, false);
		Component inventoryTitle = minecraft.player.getInventory().getDisplayName();
		graphics.text(minecraft.font, inventoryTitle, left + 8, top + imageHeight - 94, LABEL_COLOR, false);

		// The player's own inventory is known, so it is shown; the container's contents come from the server.
		Inventory inventory = minecraft.player.getInventory();
		int inventoryTop = shulker ? 84 : 18 + rows * 18 + 13;
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				drawItem(graphics, minecraft, inventory, column + row * 9 + 9, left + 8 + column * 18, top + inventoryTop + row * 18);
			}
		}
		for (int column = 0; column < 9; column++) {
			drawItem(graphics, minecraft, inventory, column, left + 8 + column * 18, top + inventoryTop + 58);
		}
	}

	private static void drawItem(GuiGraphicsExtractor graphics, Minecraft minecraft, Inventory inventory, int slot, int x, int y) {
		var stack = inventory.getItem(slot);
		if (!stack.isEmpty()) {
			graphics.item(stack, x, y);
			graphics.itemDecorations(minecraft.font, stack, x, y);
		}
	}

	private static int scale(int argb, float alpha) {
		int a = Math.round((argb >>> 24) * alpha);
		return a << 24 | argb & 0x00FFFFFF;
	}

	public static void clear() {
		active = false;
		LIDS[0] = LIDS[1] = null;
	}
}
