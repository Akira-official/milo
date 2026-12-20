package dev.milo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.milo.core.Feature;
import dev.milo.features.block.BlockRevert;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class BlockRollbackMixin {
	/** {@code syncBlockState} is only reached when the server disagreed with a prediction. */
	@WrapOperation(method = "syncBlockState",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
	private boolean milo$easeRollback(ClientLevel level, BlockPos pos, BlockState server, int flags, Operation<Boolean> original) {
		if (Feature.BLOCK_REVERT.active()) {
			try {
				BlockRevert.beforeRollback(level, pos, level.getBlockState(pos), server);
			} catch (Throwable t) {
				Feature.BLOCK_REVERT.fail(t);
				BlockRevert.releaseAll();
			}
		}
		try {
			return original.call(level, pos, server, flags);
		} finally {
			BlockRevert.afterRollback();
		}
	}

	@Inject(method = "sendBlockUpdated", at = @At("HEAD"), cancellable = true)
	private void milo$deferRedraw(BlockPos pos, BlockState old, BlockState current, int flags, CallbackInfo ci) {
		if (BlockRevert.isDeferred(pos)) {
			ci.cancel();
		}
	}

	@Inject(method = "setBlocksDirty", at = @At("HEAD"), cancellable = true)
	private void milo$deferRedraw(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
		if (BlockRevert.isDeferred(pos)) {
			ci.cancel();
		}
	}
}
