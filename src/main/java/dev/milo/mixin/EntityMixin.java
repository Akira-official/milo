package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.features.entity.EntityBuffer;
import dev.milo.features.entity.EntityMotion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class EntityMixin implements EntityMotion.Holder {
	@Unique
	private EntityMotion milo$motion;

	@Shadow
	public abstract Level level();

	@Override
	public EntityMotion milo$motion() {
		return milo$motion;
	}

	@Override
	public void milo$setMotion(EntityMotion motion) {
		milo$motion = motion;
	}

	@Inject(method = "moveOrInterpolateTo(Lnet/minecraft/world/entity/PositionPath;FFZ)V", at = @At("HEAD"))
	private void milo$recordServerMove(@Nullable PositionPath path, float yRot, float xRot, boolean hasRotation, CallbackInfo ci) {
		if (path != null && Feature.ENTITY_BUFFER.active() && level().isClientSide()) {
			try {
				EntityBuffer.onServerMove((Entity) (Object) this, path);
			} catch (Throwable t) {
				Feature.ENTITY_BUFFER.fail(t);
			}
		}
	}
}
