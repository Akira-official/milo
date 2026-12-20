package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.features.block.BlockRevert;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Particles inside a block that is easing back into view would be lit as if buried. Light them from above instead. */
@Mixin(Particle.class)
abstract class ParticleMixin {
	@WrapOperation(method = "getLightCoords",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/LightCoordsUtil;getLightCoords(Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/core/BlockPos;)I"))
	private int milo$lightAboveGhost(BlockAndLightGetter level, BlockPos pos, Operation<Integer> original) {
		return original.call(level, BlockRevert.isGrowing(pos) ? pos.above() : pos);
	}
}
