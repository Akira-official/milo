package dev.milo.hud;

import dev.milo.config.MiloConfig;
import dev.milo.core.ConnectionMonitor;
import dev.milo.core.Feature;
import dev.milo.core.Milo;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.Locale;

/** Small overlay with measured connection values. Anything not measured yet is shown as a dash. */
public final class ConnectionHud {
	private static final int PADDING = 3;
	private static final int LINE_HEIGHT = 10;
	private static final int REFRESH_TICKS = 10;
	private static final int TEXT_COLOR = 0xFFE6E6E6;
	private static final int BACKGROUND_COLOR = 0x80101010;

	private static final FormattedCharSequence[] LINES = new FormattedCharSequence[3];
	private static ConnectionMonitor.Quality quality = ConnectionMonitor.Quality.UNKNOWN;
	private static int width;
	private static int ticks;

	private ConnectionHud() {
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Milo.ID, "connection"), ConnectionHud::extract);
	}

	/** Text is rebuilt twice a second, not every frame. */
	public static void tick() {
		if (!Feature.HUD.active() || ticks++ % REFRESH_TICKS != 0) {
			return;
		}
		try {
			refresh();
		} catch (Throwable t) {
			Feature.HUD.fail(t);
		}
	}

	public static void refresh() {
		ConnectionMonitor connection = Milo.CONNECTION;
		long now = System.nanoTime();
		quality = connection.quality(now);
		boolean measured = connection.clock.hasTps();

		String ping = connection.hasPing() ? String.format(Locale.ROOT, "%.0f ms", connection.pingMs()) : "-";
		String jitter = measured ? String.format(Locale.ROOT, "%.0f ms", connection.clock.jitterMs()) : "-";
		String tps = measured ? String.format(Locale.ROOT, "%.1f", connection.clock.tps(now)) : "-";
		String action = connection.hasActionDelay(now) ? String.format(Locale.ROOT, "%.0f ms", connection.actionDelayMs()) : "-";

		LINES[0] = Component.translatable("milo.hud.quality." + quality.name().toLowerCase(Locale.ROOT)).getVisualOrderText();
		LINES[1] = Component.translatable("milo.hud.network", ping, jitter).getVisualOrderText();
		LINES[2] = Component.translatable("milo.hud.server", tps, action, connection.clock.recentStalls(now)).getVisualOrderText();

		width = 0;
		for (FormattedCharSequence line : LINES) {
			width = Math.max(width, Minecraft.getInstance().font.width(line));
		}
		width += PADDING * 2;
	}

	private static void extract(GuiGraphicsExtractor graphics) {
		if (!Feature.HUD.active() || Minecraft.getInstance().getDebugOverlay().showDebugScreen()
				|| Minecraft.getInstance().gui.screen() instanceof HudPositionScreen) {
			return;
		}
		try {
			MiloConfig.Hud config = Milo.config().hud;
			draw(graphics, left(config, graphics.guiWidth()), top(config, graphics.guiHeight()), config.background);
		} catch (Throwable t) {
			Feature.HUD.fail(t);
		}
	}

	static void draw(GuiGraphicsExtractor graphics, int x, int y, boolean background) {
		if (LINES[0] == null) {
			return;
		}
		if (background) {
			graphics.fill(x, y, x + width, y + height(), BACKGROUND_COLOR);
		}
		for (int i = 0; i < LINES.length; i++) {
			int color = i == 0 ? color(quality) : TEXT_COLOR;
			graphics.text(Minecraft.getInstance().font, LINES[i], x + PADDING, y + PADDING + i * LINE_HEIGHT, color);
		}
	}

	static int left(MiloConfig.Hud config, int screenWidth) {
		return (int) Math.round(config.x * Math.max(0, screenWidth - width));
	}

	static int top(MiloConfig.Hud config, int screenHeight) {
		return (int) Math.round(config.y * Math.max(0, screenHeight - height()));
	}

	static int width() {
		return width;
	}

	static int height() {
		return PADDING * 2 + LINES.length * LINE_HEIGHT - 2;
	}

	private static int color(ConnectionMonitor.Quality quality) {
		return switch (quality) {
			case GOOD -> 0xFF6BD66B;
			case FAIR -> 0xFFF2C14E;
			case POOR -> 0xFFF2685E;
			case UNKNOWN -> 0xFFA0A0A0;
		};
	}
}
