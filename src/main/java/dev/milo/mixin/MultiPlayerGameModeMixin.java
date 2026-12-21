package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.features.instant.ContainerPreview;
import dev.milo.features.instant.ItemGhosts;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Local;
import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.core.PredictionLog;
import dev.milo.features.container.ContainerFeedback;
import dev.milo.features.hit.HitFeedback;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import net.minecraft.network.HashedStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes the player's actions and shows their results early. Nothing here changes what vanilla sends or when.
 */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
	private static final String SEND = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V";

	@Inject(method = "startPrediction", at = @At(value = "INVOKE", target = SEND))
	private void milo$timeAction(ClientLevel level, PredictiveAction action, CallbackInfo ci, @Local(name = "sequence") int sequence) {
		Milo.CONNECTION.onSequenceSent(sequence);
	}

	@Inject(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;attack(Lnet/minecraft/world/entity/Entity;)V"))
	private void milo$attackFeedback(Player player, Entity target, CallbackInfo ci) {
		if (Feature.HIT_FEEDBACK.active() && player instanceof LocalPlayer local) {
			try {
				HitFeedback.onAttack(local, target);
			} catch (Throwable t) {
				Feature.HIT_FEEDBACK.fail(t);
			}
		}
	}

	@Inject(method = "handleContainerInput", at = @At(value = "INVOKE", target = SEND))
	private void milo$markPredictedSlots(int containerId, int slotNum, int buttonNum, ContainerInput input, Player player, CallbackInfo ci,
			@Local(name = "changedSlots") Int2ObjectMap<HashedStack> changedSlots) {
		if (!Feature.CONTAINER_FEEDBACK.active()) {
			return;
		}
		try {
			AbstractContainerMenu menu = player.containerMenu;
			long now = System.nanoTime();
			for (int slot : changedSlots.keySet()) {
				ContainerFeedback.onPredicted(menu.getSlot(slot), now);
			}
			if (slotNum >= 0 && slotNum < menu.slots.size()) {
				ContainerFeedback.onPredicted(menu.getSlot(slotNum), now);
			}
			PredictionLog.made(Feature.CONTAINER_FEEDBACK);
		} catch (Throwable t) {
			Feature.CONTAINER_FEEDBACK.fail(t);
		}
	}

	@WrapOperation(method = "dropItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;removeFromSelected(Z)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack milo$tossAtOnce(Inventory inventory, boolean all, Operation<ItemStack> original, @Local(argsOnly = true) LocalPlayer player) {
		ItemStack removed = original.call(inventory, all);
		if (!removed.isEmpty() && Feature.INSTANT_TOSS.active()) {
			try {
				ItemGhosts.onToss(player, removed);
			} catch (Throwable t) {
				Feature.INSTANT_TOSS.fail(t);
			}
		}
		return removed;
	}

	@Unique
	private BlockState milo$breaking;

	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void milo$rememberBroken(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		Minecraft minecraft = Minecraft.getInstance();
		milo$breaking = minecraft.level == null ? null : minecraft.level.getBlockState(pos);
	}

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void milo$dropAtOnce(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		BlockState state = milo$breaking;
		milo$breaking = null;
		LocalPlayer player = Minecraft.getInstance().player;
		if (!cir.getReturnValueZ() || state == null || player == null || player.getAbilities().instabuild || !Feature.INSTANT_DROPS.active()) {
			return;
		}
		try {
			ItemGhosts.onBreak(player, pos, state);
		} catch (Throwable t) {
			Feature.INSTANT_DROPS.fail(t);
		}
	}

	@WrapOperation(method = "performUseItemOn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;useWithoutItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
	private InteractionResult milo$previewContainer(BlockState state, Level level, Player player, BlockHitResult hit, Operation<InteractionResult> original) {
		InteractionResult result = original.call(state, level, player, hit);
		if (result.consumesAction() && level.isClientSide() && Feature.INSTANT_CONTAINERS.active()) {
			try {
				ContainerPreview.onUse(level, player, hit.getBlockPos(), state);
			} catch (Throwable t) {
				Feature.INSTANT_CONTAINERS.fail(t);
			}
		}
		return result;
	}
}
