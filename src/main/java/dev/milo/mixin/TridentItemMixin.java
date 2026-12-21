package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.milo.core.Feature;
import dev.milo.features.instant.ProjectileGhosts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;

/** Throws a ghost trident at the point where vanilla throws the real one on the server only. Riptide is left alone. */
@Mixin(TridentItem.class)
abstract class TridentItemMixin {
	@WrapOperation(method = "releaseUsing", constant = @Constant(classValue = ServerLevel.class, ordinal = 0))
	private boolean milo$throwAtOnce(Object level, Operation<Boolean> original, @Local(argsOnly = true) ItemStack trident,
			@Local(argsOnly = true) LivingEntity entity, @Local float riptideStrength, @Local Holder<SoundEvent> sound) {
		boolean onServer = original.call(level);
		if (!onServer && riptideStrength == 0.0F && level instanceof ClientLevel client && entity instanceof Player player
				&& player == Minecraft.getInstance().player && Feature.INSTANT_PROJECTILES.active()) {
			try {
				ProjectileGhosts.onTridentThrow(client, player, trident, sound);
			} catch (Throwable t) {
				Feature.INSTANT_PROJECTILES.fail(t);
			}
		}
		return onServer;
	}
}
