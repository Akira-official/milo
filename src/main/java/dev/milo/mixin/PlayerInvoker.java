package dev.milo.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's own rules, so local feedback matches what the server will decide. */
@Mixin(Player.class)
public interface PlayerInvoker {
	@Invoker("canCriticalAttack")
	boolean milo$canCriticalAttack(Entity target);

	@Invoker("isSweepAttack")
	boolean milo$isSweepAttack(boolean fullStrengthAttack, boolean criticalAttack, boolean knockbackAttack);
}
