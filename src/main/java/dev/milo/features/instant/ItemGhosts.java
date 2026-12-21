package dev.milo.features.instant;

import dev.milo.core.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Items the player causes to appear: a stack thrown with the drop key, and the drop of a broken block. Both are
 * shown at once as ghosts. Block drops are only shown once the server has dropped exactly the same thing for the
 * same block and tool twice in a row.
 */
public final class ItemGhosts {
	private static final double TOSS_LIMIT = 1.2;
	private static final double DROP_LIMIT = 1.5;
	/** How far from the broken block's centre the server spawns its drops, plus a margin. */
	private static final double DROP_MATCH_DISTANCE = 1.0;

	private record DropKey(BlockState state, Item tool, ItemEnchantments enchantments) {
	}

	/** One item stack as dropped, compared by item, count and components. */
	private record Drop(ItemStack stack) {
		@Override
		public boolean equals(Object other) {
			return other instanceof Drop drop && ItemStack.matches(stack, drop.stack);
		}

		@Override
		public int hashCode() {
			return ItemStack.hashItemAndComponents(stack) * 31 + stack.getCount();
		}
	}

	private static final class Break {
		final BlockPos pos;
		final BlockState state;
		final DropKey key;
		final long born = System.nanoTime();
		final long window = Instant.replyNanos();
		final List<ItemEntity> items = new ArrayList<>(2);

		Break(BlockPos pos, BlockState state, DropKey key) {
			this.pos = pos;
			this.state = state;
			this.key = key;
		}
	}

	private static final DropMemory<DropKey> MEMORY = new DropMemory<>();
	private static final List<Break> BREAKS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private ItemGhosts() {
	}

	/** The player tossed a stack with the drop key. Mirrors {@code LivingEntity.createItemStackToDrop}. */
	public static void onToss(LocalPlayer player, ItemStack stack) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || stack.isEmpty()) {
			return;
		}
		ItemEntity ghost = new ItemEntity(level, player.getX(), player.getEyeY() - 0.3F, player.getZ(), stack.copy());
		float sinX = Mth.sin(player.getXRot() * (float) (Math.PI / 180.0));
		float cosX = Mth.cos(player.getXRot() * (float) (Math.PI / 180.0));
		float sinY = Mth.sin(player.getYRot() * (float) (Math.PI / 180.0));
		float cosY = Mth.cos(player.getYRot() * (float) (Math.PI / 180.0));
		float dir = RANDOM.nextFloat() * (float) (Math.PI * 2);
		float pow2 = 0.02F * RANDOM.nextFloat();
		ghost.setDeltaMovement(
				-sinY * cosX * 0.3F + Math.cos(dir) * pow2,
				-sinX * 0.3F + 0.1F + (RANDOM.nextFloat() - RANDOM.nextFloat()) * 0.1F,
				cosY * cosX * 0.3F + Math.sin(dir) * pow2);
		ghost.setPickUpDelay(40);
		Ghosts.spawn(ghost, Feature.INSTANT_TOSS, TOSS_LIMIT, stack.copy(), null, null);
	}

	/** The player broke a block in survival; vanilla has already removed it on the client. */
	public static void onBreak(LocalPlayer player, BlockPos pos, BlockState state) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || state.isAir()) {
			return;
		}
		ItemStack tool = player.getMainHandItem();
		DropKey key = new DropKey(state, tool.getItem(), tool.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
		BREAKS.add(new Break(pos.immutable(), state, key));
		if (BREAKS.size() > 64) {
			BREAKS.removeFirst();
		}
		if (!Feature.INSTANT_DROPS.active() || !(MEMORY.predict(key) instanceof Drop drop)) {
			return;
		}
		// Mirrors Block.popResource; the item's own constructor adds the same random toss.
		double half = net.minecraft.world.entity.EntityTypes.ITEM.getHeight() / 2.0;
		double x = pos.getX() + 0.5 + Mth.nextDouble(RANDOM, -0.25, 0.25);
		double y = pos.getY() + 0.5 + Mth.nextDouble(RANDOM, -0.25, 0.25) - half;
		double z = pos.getZ() + 0.5 + Mth.nextDouble(RANDOM, -0.25, 0.25);
		ItemEntity ghost = new ItemEntity(level, x, y, z, drop.stack().copy());
		ghost.setDefaultPickUpDelay();
		Ghosts.spawn(ghost, Feature.INSTANT_DROPS, DROP_LIMIT, drop.stack().copy(), pos.immutable(), state);
	}

	/** Called for every entity the client adds: counts the server's drops for recent breaks. */
	public static void onEntityLoad(Entity entity) {
		if (BREAKS.isEmpty() || !(entity instanceof ItemEntity item) || entity.getId() < 0) {
			return;
		}
		long now = System.nanoTime();
		Break nearest = null;
		double nearestDistance = DROP_MATCH_DISTANCE;
		for (Break b : BREAKS) {
			if (now - b.born > b.window) {
				continue;
			}
			double distance = Math.sqrt(entity.distanceToSqr(b.pos.getX() + 0.5, b.pos.getY() + 0.5, b.pos.getZ() + 0.5));
			if (distance <= nearestDistance) {
				nearest = b;
				nearestDistance = distance;
			}
		}
		if (nearest != null) {
			nearest.items.add(item);
		}
	}

	/** Called once per client tick: learns from breaks whose drops have had time to arrive. */
	public static void tick() {
		if (BREAKS.isEmpty()) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			BREAKS.clear();
			return;
		}
		long now = System.nanoTime();
		Iterator<Break> iterator = BREAKS.iterator();
		while (iterator.hasNext()) {
			Break b = iterator.next();
			if (now - b.born <= b.window) {
				continue;
			}
			iterator.remove();
			if (level.getBlockState(b.pos) == b.state) {
				continue; // the break was refused: nothing to learn
			}
			learn(b);
		}
	}

	private static void learn(Break b) {
		if (b.items.size() != 1) {
			MEMORY.observe(b.key, DropMemory.NOTHING_TO_PREDICT);
			return;
		}
		ItemStack stack = b.items.getFirst().getItem();
		MEMORY.observe(b.key, stack.isEmpty() ? DropMemory.NOTHING_TO_PREDICT : new Drop(stack.copy()));
	}

	/** Forgets everything, including what was learned: drops can differ between servers. */
	public static void clear() {
		BREAKS.clear();
		MEMORY.clear();
	}
}
