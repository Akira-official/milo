package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.milo.core.Feature;
import dev.milo.features.instant.ProjectileGhosts;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;

/**
 * At the exact check where vanilla spawns a thrown item on the server only, the client spawns a ghost of it. By
 * then vanilla has already checked everything that decides whether the throw happens.
 */
@Mixin({SnowballItem.class, EggItem.class, EnderpearlItem.class, ExperienceBottleItem.class, ThrowablePotionItem.class})
abstract class ThrowableItemMixin {
	@WrapOperation(method = "use", constant = @Constant(classValue = ServerLevel.class, ordinal = 0))
	private boolean milo$throwAtOnce(Object level, Operation<Boolean> original, @Local(argsOnly = true) Player player,
			@Local(argsOnly = true) InteractionHand hand) {
		boolean onServer = original.call(level);
		if (!onServer && level instanceof ClientLevel client && Feature.INSTANT_PROJECTILES.active() && player == net.minecraft.client.Minecraft.getInstance().player) {
			try {
				ProjectileGhosts.onThrow((Item) (Object) this, client, player, player.getItemInHand(hand));
			} catch (Throwable t) {
				Feature.INSTANT_PROJECTILES.fail(t);
			}
		}
		return onServer;
	}
}
