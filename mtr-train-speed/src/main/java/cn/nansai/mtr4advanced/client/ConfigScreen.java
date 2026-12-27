package cn.nansai.mtr4advanced.client;

import cn.nansai.mtr4advanced.Config;
import cn.nansai.mtr4advanced.I18n;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.screen.MTRScreenBase;

/** ModMenu 的「MTR4 Advanced 设置」界面：HUD 开关、参考 P/B 档位、停车对标评分开关。 */
public class ConfigScreen extends MTRScreenBase {

	private static final int ROW_GAP = 4;

	private ButtonWidgetExtension buttonHud;
	private ButtonWidgetExtension buttonPower;
	private ButtonWidgetExtension buttonBrake;
	private ButtonWidgetExtension buttonScore;
	private int rowX;
	private int rowWidth;
	private int rowY;

	public ConfigScreen(org.mtr.mapping.holder.Screen screen) {
		super(screen);
	}

	@Override
	protected void init2() {
		super.init2();
		Config.load();
		final int scaledWidth = MinecraftClient.getInstance().getWindow().getScaledWidth();
		rowWidth = Math.min(IGui.SQUARE_SIZE * 16, Math.max(IGui.SQUARE_SIZE * 10, scaledWidth - IGui.SQUARE_SIZE * 2));
		rowX = (scaledWidth - rowWidth) / 2;
		rowY = IGui.SQUARE_SIZE * 3;
		if (buttonHud == null) {
			buttonHud = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, hudText(), b -> {
				Config.setDebugHud(!Config.debugHud);
				buttonHud.setMessage2(Text.cast(hudText()));
			});
		}
		if (buttonPower == null) {
			buttonPower = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, powerText(), b -> {
				Config.setHudPowerNotch(Config.hudPowerNotch % 5 + 1);
				buttonPower.setMessage2(Text.cast(powerText()));
			});
		}
		if (buttonBrake == null) {
			buttonBrake = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, brakeText(), b -> {
				Config.setHudBrakeNotch(Config.hudBrakeNotch % 5 + 1);
				buttonBrake.setMessage2(Text.cast(brakeText()));
			});
		}
		if (buttonScore == null) {
			buttonScore = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, scoreText(), b -> {
				Config.setHudStoppingScore(!Config.hudStoppingScore);
				buttonScore.setMessage2(Text.cast(scoreText()));
			});
		}
		final ButtonWidgetExtension[] buttons = {buttonHud, buttonPower, buttonBrake, buttonScore};
		for (int i = 0; i < buttons.length; i++) {
			IDrawing.setPositionAndWidth(buttons[i], rowX, rowY + i * (IGui.SQUARE_SIZE + ROW_GAP), rowWidth);
			((ScreenExtension) (Object) this).addChild(new ClickableWidget(buttons[i]));
		}
		buttonHud.setMessage2(Text.cast(hudText()));
		buttonPower.setMessage2(Text.cast(powerText()));
		buttonBrake.setMessage2(Text.cast(brakeText()));
		buttonScore.setMessage2(Text.cast(scoreText()));
	}

	private org.mtr.mapping.holder.MutableText hudText() {
		return I18n.text("mtr4a.gui.config.hud", I18n.text(Config.debugHud ? "mtr4a.gui.config.on" : "mtr4a.gui.config.off"));
	}

	private org.mtr.mapping.holder.MutableText powerText() {
		return I18n.text("mtr4a.gui.config.power", Config.hudPowerNotch);
	}

	private org.mtr.mapping.holder.MutableText brakeText() {
		return I18n.text("mtr4a.gui.config.brake", Config.hudBrakeNotch);
	}

	private org.mtr.mapping.holder.MutableText scoreText() {
		return I18n.text("mtr4a.gui.config.score", I18n.text(Config.hudStoppingScore ? "mtr4a.gui.config.on" : "mtr4a.gui.config.off"));
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		super.render(graphicsHolder, mouseX, mouseY, delta);
		graphicsHolder.drawText(I18n.text("mtr4a.gui.config.title"), rowX, IGui.SQUARE_SIZE, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(TextHelper.literal("P" + Config.hudPowerNotch + "B" + Config.hudBrakeNotch), rowX, rowY + 4 * (IGui.SQUARE_SIZE + ROW_GAP) + 6, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(I18n.text("mtr4a.gui.config.note"), rowX, rowY + 4 * (IGui.SQUARE_SIZE + ROW_GAP) + 20, 0xFFA0A0A0, false, GraphicsHolder.getDefaultLight());
	}
}
