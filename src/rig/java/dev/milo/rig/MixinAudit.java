package dev.milo.rig;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * With -Dmilo.audit=true: once the game has started, loads every class a mixin targets, so a mixin that does not
 * fit its target fails here instead of later in play, then quits. Prints MIXIN AUDIT OK when all applied.
 */
public final class MixinAudit implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		if (!Boolean.getBoolean("milo.audit")) {
			return;
		}
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			try {
				MixinEnvironment.getCurrentEnvironment().audit();
				System.out.println("MIXIN AUDIT OK");
			} catch (Throwable t) {
				System.out.println("MIXIN AUDIT FAILED");
				t.printStackTrace(System.out);
			}
			client.stop();
		});
	}
}
