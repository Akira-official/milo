package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.container.ContainerFeedback;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin extends AbstractWidget {
	@Shadow
	@Final
	private Slot slot;

	private SlotWidgetMixin(int x, int y, int width, int height, Component message) {
		super(x, y, width, height, message);
	}

	@Inject(method = "extractWidgetRenderState", at = @At("TAIL"))
	private void milo$drawCorrection(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (Feature.CONTAINER_FEEDBACK.active() && slot.isActive()) {
			ContainerFeedback.drawCorrection(graphics, slot, getX() + 1, getY() + 1);
		}
	}
}
