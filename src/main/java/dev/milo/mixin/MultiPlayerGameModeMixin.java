package dev.milo.mixin;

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

/** Observes the player's actions. Nothing here changes what vanilla sends or when. */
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
}
