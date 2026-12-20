package dev.milo.mixin;

import dev.milo.features.clock.VisualClock;
import net.minecraft.client.ClientClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ClientClockManager.ClientClockInstance.class)
abstract class ClientClockInstanceMixin implements VisualClock.Offset {
	@Unique
	private double milo$offset;
	@Unique
	private long milo$before;

	@Override
	public double milo$offset() {
		return milo$offset;
	}

	@Override
	public void milo$setOffset(double ticks) {
		milo$offset = ticks;
	}

	@Override
	public long milo$before() {
		return milo$before;
	}

	@Override
	public void milo$setBefore(long ticks) {
		milo$before = ticks;
	}
}
