package dev.milo.mixin;

import dev.milo.features.container.ContainerFeedback;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Slot.class)
abstract class SlotMixin implements ContainerFeedback.Marks {
	@Unique
	private long milo$predictedAt;
	@Unique
	private long milo$correctedAt;

	@Override
	public long milo$predictedAt() {
		return milo$predictedAt;
	}

	@Override
	public void milo$setPredictedAt(long nanos) {
		milo$predictedAt = nanos;
	}

	@Override
	public long milo$correctedAt() {
		return milo$correctedAt;
	}

	@Override
	public void milo$setCorrectedAt(long nanos) {
		milo$correctedAt = nanos;
	}
}
