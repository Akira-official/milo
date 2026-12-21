import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Draws the mod icon shown in Mod Menu:
 *   java tools/MakeIcon.java
 */
public class MakeIcon {
	static final Color BG = new Color(0x0d1117), LINE = new Color(0x30363d), TEXT = new Color(0xe6edf3),
			MUTED = new Color(0x8b949e), VANILLA = new Color(0xf0883e), MILO = new Color(0x3fb950);

	public static void main(String[] args) throws Exception {
		icon(new File("src/main/resources/assets/milo/icon.png"));
	}

	static Graphics2D smooth(BufferedImage image) {
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		return g;
	}

	/** 128 px icon: a row of blocks going from scattered (lag) to an even line, on a dark tile. */
	static void icon(File file) throws Exception {
		int s = 128;
		BufferedImage image = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = smooth(image);
		g.setColor(BG);
		g.fillRoundRect(0, 0, s, s, 28, 28);
		g.setColor(LINE);
		g.setStroke(new BasicStroke(2));
		g.drawRoundRect(1, 1, s - 3, s - 3, 28, 28);
		int[] lift = {14, -10, 6, 0, 0, 0};
		for (int i = 0; i < 6; i++) {
			int x = 12 + i * 18, y = 72 + lift[i];
			g.setColor(i < 3 ? new Color(VANILLA.getRed(), VANILLA.getGreen(), VANILLA.getBlue(), 110 + i * 50) : MILO);
			g.fillRoundRect(x, y, 15, 15, 4, 4);
		}
		g.setColor(TEXT);
		g.setFont(new Font("SansSerif", Font.BOLD, 40));
		g.drawString("Milo", 14, 50);
		g.dispose();
		ImageIO.write(image, "png", file);
	}
}
