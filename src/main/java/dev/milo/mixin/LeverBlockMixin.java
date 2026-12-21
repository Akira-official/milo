package dev.milo.mixin;

import dev.milo.core.Feature;
import dev.milo.core.PredictionLog;
import dev.milo.features.instant.Instant;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Flips a lever on the client the moment it is used, as vanilla already does for doors, trapdoors, fence gates and
 * buttons. The change is made inside vanilla's block prediction, so the server's answer replaces it either way.
 */
@Mixin(LeverBlock.class)
abstract class LeverBlockMixin {
	@Inject(method = "useWithoutItem", at = @At("RETURN"))
	private void milo$flipAtOnce(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
			CallbackInfoReturnable<InteractionResult> cir) {
		if (!level.isClientSide() || !Feature.INSTANT_LEVERS.active()) {
			return;
		}
		try {
			BlockState after = state.cycle(LeverBlock.POWERED);
			// Same flags vanilla uses for a door on the client: redraw now, no neighbour updates.
			level.setBlock(pos, after, 10);
			Instant.playEarly(SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
					0.3F, after.getValue(LeverBlock.POWERED) ? 0.6F : 0.5F, 1.0);
			PredictionLog.made(Feature.INSTANT_LEVERS);
		} catch (Throwable t) {
			Feature.INSTANT_LEVERS.fail(t);
		}
	}
}
