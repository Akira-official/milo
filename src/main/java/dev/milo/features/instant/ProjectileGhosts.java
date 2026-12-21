package dev.milo.features.instant;

import dev.milo.core.Feature;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * Projectiles the player fires appear and fly at once. They are created at exactly the point where vanilla
 * creates the real one on the server, with the same entity, position, direction and speed, so every condition
 * vanilla checks (cooldowns, ammunition, charge) has already passed.
 */
public final class ProjectileGhosts {
	/** Inaccuracy alone moves a projectile a few tenths of a block over its flight. */
	private static final double LIMIT = 1.5;
	private static final RandomSource RANDOM = RandomSource.create();

	private ProjectileGhosts() {
	}

	/** A throwable item was used. Mirrors {@code Projectile.spawnProjectileFromRotation} and the item's throw sound. */
	public static void onThrow(Item item, ClientLevel level, Player player, ItemStack stack) {
		ItemStack one = stack.copyWithCount(1);
		Projectile ghost;
		float yOffset = 0.0F;
		float pow = 1.5F;
		SoundEvent sound;
		SoundSource source = SoundSource.NEUTRAL;
		if (item instanceof SnowballItem) {
			ghost = new Snowball(level, player, one);
			sound = SoundEvents.SNOWBALL_THROW;
		} else if (item instanceof EggItem) {
			ghost = new ThrownEgg(level, player, one);
			sound = SoundEvents.EGG_THROW;
			source = SoundSource.PLAYERS;
		} else if (item instanceof EnderpearlItem) {
			ghost = new ThrownEnderpearl(level, player, one);
			sound = SoundEvents.ENDER_PEARL_THROW;
		} else if (item instanceof ExperienceBottleItem) {
			ghost = new ThrownExperienceBottle(level, player, one);
			yOffset = -20.0F;
			pow = 0.7F;
			sound = SoundEvents.EXPERIENCE_BOTTLE_THROW;
		} else if (item instanceof SplashPotionItem) {
			ghost = new ThrownSplashPotion(level, player, one);
			yOffset = -20.0F;
			pow = 0.5F;
			sound = SoundEvents.SPLASH_POTION_THROW;
			source = SoundSource.PLAYERS;
		} else if (item instanceof LingeringPotionItem) {
			ghost = new ThrownLingeringPotion(level, player, one);
			yOffset = -20.0F;
			pow = 0.5F;
			sound = SoundEvents.LINGERING_POTION_THROW;
			source = SoundSource.NEUTRAL;
		} else {
			return;
		}
		ghost.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, 1.0F);
		Ghosts.spawn(ghost, Feature.INSTANT_PROJECTILES, LIMIT, null, null, null);
		// Every throwable uses this volume and pitch; the server's copy of the sound is skipped.
		Instant.playEarly(sound, source, player.getX(), player.getY(), player.getZ(), 0.5F, 0.4F / (RANDOM.nextFloat() * 0.4F + 0.8F), 2.0);
	}

	/** A bow was released with enough charge. Mirrors {@code BowItem.releaseUsing} and {@code ProjectileWeaponItem.shoot}. */
	public static void onBowShot(ClientLevel level, Player player, ItemStack bow, List<ItemStack> fired, float power) {
		for (ItemStack projectile : fired) {
			ArrowItem arrowItem = projectile.getItem() instanceof ArrowItem a ? a : (ArrowItem) Items.ARROW;
			AbstractArrow arrow = arrowItem.createArrow(level, projectile, player, bow);
			if (power == 1.0F) {
				arrow.setCritArrow(true);
			}
			arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, power * 3.0F, 1.0F);
			Ghosts.spawn(arrow, Feature.INSTANT_PROJECTILES, LIMIT, null, null, null);
		}
		Instant.playEarly(SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
				1.0F / (RANDOM.nextFloat() * 0.4F + 1.2F) + power * 0.5F, 2.0);
	}

	/** A trident was thrown (not a riptide). Mirrors {@code TridentItem.releaseUsing}. */
	public static void onTridentThrow(ClientLevel level, Player player, ItemStack trident, Holder<SoundEvent> sound) {
		ThrownTrident ghost = new ThrownTrident(level, player, trident.copyWithCount(1));
		ghost.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.5F, 1.0F);
		Ghosts.spawn(ghost, Feature.INSTANT_PROJECTILES, LIMIT, null, null, null);
		// The server plays this one from the trident itself, so it is matched near the thrower.
		Instant.playEarly(sound, SoundSource.PLAYERS, ghost.getX(), ghost.getY(), ghost.getZ(), 1.0F, 1.0F, 3.0);
	}
}
