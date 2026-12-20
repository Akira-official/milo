package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.container.ContainerFeedback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** These two methods are how server slot updates reach a menu on the client. */
@Mixin(AbstractContainerMenu.class)
abstract class ContainerMenuMixin {
	@Shadow
	public abstract Slot getSlot(int index);

	@Inject(method = "setItem", at = @At("HEAD"))
	private void milo$checkSlot(int slot, int stateId, ItemStack item, CallbackInfo ci) {
		if (Feature.CONTAINER_FEEDBACK.active() && Minecraft.getInstance().isSameThread()) {
			try {
				ContainerFeedback.onServerSlot(getSlot(slot), item);
			} catch (Throwable t) {
				Feature.CONTAINER_FEEDBACK.fail(t);
			}
		}
	}

	@Inject(method = "initializeContents", at = @At("HEAD"))
	private void milo$checkSlots(int stateId, List<ItemStack> items, ItemStack carried, CallbackInfo ci) {
		if (Feature.CONTAINER_FEEDBACK.active() && Minecraft.getInstance().isSameThread()) {
			try {
				for (int i = 0; i < items.size(); i++) {
					ContainerFeedback.onServerSlot(getSlot(i), items.get(i));
				}
			} catch (Throwable t) {
				Feature.CONTAINER_FEEDBACK.fail(t);
			}
		}
	}
}
