package dev.milo.hud;

import dev.milo.config.MiloConfig;
import dev.milo.core.Milo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Drag the overlay to move it. Closing the screen saves. */
public final class HudPositionScreen extends Screen {
	private final @Nullable Screen parent;
	private boolean dragging;
	private double grabX;
	private double grabY;

	public HudPositionScreen(@Nullable Screen parent) {
		super(Component.translatable("milo.hud.move.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ConnectionHud.refresh();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		MiloConfig.Hud config = Milo.config().hud;
		Component hint = Component.translatable("milo.hud.move.hint");
		graphics.text(font, hint, (width - font.width(hint)) / 2, height / 2, 0xFFFFFFFF);
		int x = ConnectionHud.left(config, width);
		int y = ConnectionHud.top(config, height);
		ConnectionHud.draw(graphics, x, y, true);
		graphics.outline(x - 1, y - 1, ConnectionHud.width() + 2, ConnectionHud.height() + 2, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		MiloConfig.Hud config = Milo.config().hud;
		grabX = event.x() - ConnectionHud.left(config, width);
		grabY = event.y() - ConnectionHud.top(config, height);
		dragging = grabX >= 0 && grabY >= 0 && grabX < ConnectionHud.width() && grabY < ConnectionHud.height();
		return dragging || super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!dragging) {
			return super.mouseDragged(event, dx, dy);
		}
		MiloConfig.Hud config = Milo.config().hud;
		config.x = Math.clamp((event.x() - grabX) / Math.max(1, width - ConnectionHud.width()), 0.0, 1.0);
		config.y = Math.clamp((event.y() - grabY) / Math.max(1, height - ConnectionHud.height()), 0.0, 1.0);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		Milo.saveConfig();
		Minecraft.getInstance().gui.setScreen(parent);
	}
}
