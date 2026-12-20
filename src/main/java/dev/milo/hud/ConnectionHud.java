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

	private static final int SAMPLE_TICKS = 20;
	private static final int GRAPH_SECONDS = 30;
	private static final int BAR_WIDTH = 2;
	private static final int ROW_HEIGHT = 8;
	private static final int GRAPH_GAP = 3;
	private static final int LABEL_COLOR = 0xFF9AA0A6;
	private static final int MISSING_COLOR = 0x60FFFFFF;
	private static final int GOOD_COLOR = 0xFF6BD66B;
	private static final int FAIR_COLOR = 0xFFF2C14E;
	private static final int POOR_COLOR = 0xFFF2685E;
	/** The ping row's scale never shrinks below this, so a steady 40 ms does not fill the row. */
	private static final double MIN_PING_SCALE_MS = 150.0;

	private static final FormattedCharSequence[] LINES = new FormattedCharSequence[3];
	/** One sample per second: what was measured then, NaN if nothing was. */
	private static final History TPS_HISTORY = new History(GRAPH_SECONDS);
	private static final History PING_HISTORY = new History(GRAPH_SECONDS);
	private static int labelWidth;
	private static FormattedCharSequence tpsLabel;
	private static FormattedCharSequence pingLabel;
	private static ConnectionMonitor.Quality quality = ConnectionMonitor.Quality.UNKNOWN;
	private static int width;
	private static int ticks;

	private ConnectionHud() {
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Milo.ID, "connection"), ConnectionHud::extract);
	}

	/** Text is rebuilt twice a second and the graph gets one sample a second, not every frame. */
	public static void tick() {
		if (!Feature.HUD.active()) {
			return;
		}
		try {
			if (ticks % SAMPLE_TICKS == 0) {
				sample();
			}
			if (ticks % REFRESH_TICKS == 0) {
				refresh();
			}
			ticks++;
		} catch (Throwable t) {
			Feature.HUD.fail(t);
		}
	}

	private static void sample() {
		ConnectionMonitor connection = Milo.CONNECTION;
		long now = System.nanoTime();
		TPS_HISTORY.add(connection.clock.hasTps() ? connection.clock.tps(now) : Double.NaN);
		PING_HISTORY.add(connection.hasPing() ? connection.pingMs() : Double.NaN);
	}

	/** Forget the last connection's history. */
	public static void reset() {
		TPS_HISTORY.clear();
		PING_HISTORY.clear();
		ticks = 0;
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
		tpsLabel = Component.translatable("milo.hud.graph.tps").getVisualOrderText();
		pingLabel = Component.translatable("milo.hud.graph.ping").getVisualOrderText();
		labelWidth = Math.max(Minecraft.getInstance().font.width(tpsLabel), Minecraft.getInstance().font.width(pingLabel)) + 3;
		if (Milo.config().hud.graph) {
			width = Math.max(width, labelWidth + GRAPH_SECONDS * BAR_WIDTH);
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
		if (Milo.config().hud.graph) {
			int top = y + PADDING + LINES.length * LINE_HEIGHT + GRAPH_GAP - 2;
			drawGraph(graphics, x + PADDING, top);
		}
	}

	/** Two rows of bars, oldest on the left: server TPS against its target, and ping. */
	private static void drawGraph(GuiGraphicsExtractor graphics, int x, int top) {
		Minecraft minecraft = Minecraft.getInstance();
		int tpsRow = top;
		int pingRow = top + ROW_HEIGHT + 2;
		graphics.text(minecraft.font, tpsLabel, x, tpsRow, LABEL_COLOR);
		graphics.text(minecraft.font, pingLabel, x, pingRow, LABEL_COLOR);
		int barsLeft = x + labelWidth + (GRAPH_SECONDS - TPS_HISTORY.size()) * BAR_WIDTH;
		double target = Math.max(1.0, Milo.CONNECTION.clock.targetTps());
		double pingScale = Math.max(MIN_PING_SCALE_MS, PING_HISTORY.max());
		for (int i = 0; i < TPS_HISTORY.size(); i++) {
			int bx = barsLeft + i * BAR_WIDTH;
			bar(graphics, bx, tpsRow, TPS_HISTORY.get(i) / target, tpsColor(TPS_HISTORY.get(i) / target));
		}
		barsLeft = x + labelWidth + (GRAPH_SECONDS - PING_HISTORY.size()) * BAR_WIDTH;
		for (int i = 0; i < PING_HISTORY.size(); i++) {
			int bx = barsLeft + i * BAR_WIDTH;
			bar(graphics, bx, pingRow, PING_HISTORY.get(i) / pingScale, pingColor(PING_HISTORY.get(i)));
		}
	}

	/** One column, filled from the bottom of its row by {@code share} (0..1). Missing samples are a faint dot. */
	private static void bar(GuiGraphicsExtractor graphics, int x, int rowTop, double share, int color) {
		int bottom = rowTop + ROW_HEIGHT;
		if (Double.isNaN(share)) {
			graphics.fill(x, bottom - 1, x + BAR_WIDTH - 1, bottom, MISSING_COLOR);
			return;
		}
		int height = Math.max(1, (int) Math.round(Math.clamp(share, 0.0, 1.0) * ROW_HEIGHT));
		graphics.fill(x, bottom - height, x + BAR_WIDTH - 1, bottom, color);
	}

	private static int tpsColor(double share) {
		return share >= 0.925 ? GOOD_COLOR : share >= 0.6 ? FAIR_COLOR : POOR_COLOR;
	}

	private static int pingColor(double ms) {
		return ms <= 120 ? GOOD_COLOR : ms <= 250 ? FAIR_COLOR : POOR_COLOR;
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
		int text = PADDING * 2 + LINES.length * LINE_HEIGHT - 2;
		return Milo.config().hud.graph ? text + GRAPH_GAP + ROW_HEIGHT * 2 + 2 : text;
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
