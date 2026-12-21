package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.milo.core.Feature;
import dev.milo.features.instant.ProjectileGhosts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;

import java.util.List;

/** Shoots a ghost arrow at the point where vanilla shoots the real one on the server only. */
@Mixin(BowItem.class)
abstract class BowItemMixin {
	@WrapOperation(method = "releaseUsing", constant = @Constant(classValue = ServerLevel.class, ordinal = 0))
	private boolean milo$shootAtOnce(Object level, Operation<Boolean> original, @Local(argsOnly = true) ItemStack bow,
			@Local(argsOnly = true) LivingEntity entity, @Local float power, @Local List<ItemStack> fired) {
		boolean onServer = original.call(level);
		if (!onServer && level instanceof ClientLevel client && entity instanceof Player player && player == Minecraft.getInstance().player
				&& !fired.isEmpty() && Feature.INSTANT_PROJECTILES.active()) {
			try {
				ProjectileGhosts.onBowShot(client, player, bow, fired, power);
			} catch (Throwable t) {
				Feature.INSTANT_PROJECTILES.fail(t);
			}
		}
		return onServer;
	}
}
