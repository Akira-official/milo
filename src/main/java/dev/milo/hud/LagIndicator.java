package dev.milo.hud;

import dev.milo.core.ConnectionMonitor;
import dev.milo.core.Feature;
import dev.milo.core.Milo;
import dev.milo.mixin.BossHealthOverlayAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.Locale;

/**
 * A small notice at the top of the screen while the server is lagging or nothing arrives from it, so players can
 * tell the lag they feel is not their own game. Works with the connection HUD switched off.
 */
public final class LagIndicator {
	private static final int SLOW_COLOR = 0xFFF2C14E;
	private static final int STALL_COLOR = 0xFFF2685E;
	private static final int BACKGROUND_COLOR = 0xA0101010;
	private static final int BOSS_BAR_SPACING = 19;

	private static final LagAlert ALERT = new LagAlert();
	private static LagAlert.State state = LagAlert.State.NONE;
	private static FormattedCharSequence text;
	private static int textWidth;

	private LagIndicator() {
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Milo.ID, "lag_indicator"), LagIndicator::extract);
	}

	/** Called every client tick while in a world. */
	public static void tick() {
		if (!Feature.LAG_INDICATOR.active()) {
			state = LagAlert.State.NONE;
			return;
		}
		try {
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.isPaused()) {
				// A paused game sends nothing; that is not lag.
				ALERT.reset();
				state = LagAlert.State.NONE;
				return;
			}
			ConnectionMonitor connection = Milo.CONNECTION;
			long now = System.nanoTime();
			double tps = connection.clock.hasTps() ? connection.clock.tps(now) : Double.NaN;
			double silent = connection.secondsSinceInbound(now);
			state = ALERT.update(now / 1.0e9, silent, tps, connection.clock.targetTps());
			text = switch (state) {
				case NONE -> null;
				case SERVER_SLOW -> Component.translatable("milo.hud.alert.slow", String.format(Locale.ROOT, "%.1f", tps)).getVisualOrderText();
				case STALLED -> Component.translatable("milo.hud.alert.stalled", String.format(Locale.ROOT, "%.1f", silent)).getVisualOrderText();
			};
			textWidth = text == null ? 0 : minecraft.font.width(text);
		} catch (Throwable t) {
			Feature.LAG_INDICATOR.fail(t);
		}
	}

	public static void reset() {
		ALERT.reset();
		state = LagAlert.State.NONE;
		text = null;
	}

	private static void extract(GuiGraphicsExtractor graphics) {
		if (text == null || !Feature.LAG_INDICATOR.active() || Minecraft.getInstance().getDebugOverlay().showDebugScreen()) {
			return;
		}
		try {
			Minecraft minecraft = Minecraft.getInstance();
			int bossBars = ((BossHealthOverlayAccessor) minecraft.gui.hud.getBossOverlay()).milo$events().size();
			int y = 3 + bossBars * BOSS_BAR_SPACING;
			int x = (graphics.guiWidth() - textWidth) / 2;
			graphics.fill(x - 4, y - 2, x + textWidth + 4, y + 10, BACKGROUND_COLOR);
			graphics.text(minecraft.font, text, x, y, state == LagAlert.State.STALLED ? STALL_COLOR : SLOW_COLOR);
		} catch (Throwable t) {
			Feature.LAG_INDICATOR.fail(t);
		}
	}
}
