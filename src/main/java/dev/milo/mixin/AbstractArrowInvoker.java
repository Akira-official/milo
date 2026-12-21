package dev.milo.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets a ghost arrow's handover tell whether an arrow has stuck. */
@Mixin(AbstractArrow.class)
public interface AbstractArrowInvoker {
	@Invoker("isInGround")
	boolean milo$isInGround();
}
