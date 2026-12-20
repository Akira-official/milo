package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.camera.CameraSmoothing;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the camera along the rubber-band offset while the player is being eased across a server correction. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private Entity entity;

	@Shadow
	private Vec3 position;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void milo$rubberBand(float partialTicks, CallbackInfo ci) {
		if (!Feature.RUBBER_BAND.active()) {
			return;
		}
		try {
			if (CameraSmoothing.sample(entity, Minecraft.getInstance().player)) {
				setPosition(position.add(CameraSmoothing.x(), CameraSmoothing.y(), CameraSmoothing.z()));
			}
		} catch (Throwable t) {
			Feature.RUBBER_BAND.fail(t);
		}
	}
}
