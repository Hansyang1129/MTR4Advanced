package cn.nansai.mtr4advanced.client;

import cn.nansai.mtr4advanced.I18n;
import cn.nansai.mtr4advanced.api.DepotRepeatAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.tool.TextCase;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.screen.MTRScreenBase;

/**
 * 「重复车场指令」的设置面板（1.2.3）：循环模式 / 循环次数 / 结束时间 / 累加延误 / 保持间隔。
 *
 * <p>值直接写到客户端手里的 Depot（DepotRepeatAccess）；关闭时 PacketUpdateData 发给服务端，
 * 与 MTR 自己的 EditDepotScreen 保存方式一致。</p>
 */
public class DepotRepeatSettingsScreen extends MTRScreenBase {

	private final Depot depot;
	private int rowX;
	private int rowWidth;
	private ButtonWidgetExtension buttonMode;
	private ButtonWidgetExtension buttonAccumulate;
	private ButtonWidgetExtension buttonHeadway;
	private TextFieldWidgetExtension fieldCount;
	private TextFieldWidgetExtension fieldEndTime;
	private TextFieldWidgetExtension fieldHeadway;
	private ButtonWidgetExtension buttonDone;
	private int headwayY;
	private int headwayButtonWidth;

	public DepotRepeatSettingsScreen(Depot depot, ScreenExtension previousScreenExtension) {
		super(previousScreenExtension);
		this.depot = depot;
	}

	private DepotRepeatAccess access() {
		return (DepotRepeatAccess) (Object) depot;
	}

	@Override
	protected void init2() {
		super.init2();
		final int scaledWidth = MinecraftClient.getInstance().getWindow().getScaledWidth();
		rowWidth = Math.min(IGui.SQUARE_SIZE * 18, Math.max(IGui.SQUARE_SIZE * 10, scaledWidth - 40));
		rowX = (scaledWidth - rowWidth) / 2;
		int y = IGui.SQUARE_SIZE * 2;

		buttonMode = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, modeText(), button -> {
			access().mtr4a$setRepeatMode((access().mtr4a$getRepeatMode() + 1) % 3);
			buttonMode.setMessage2(Text.cast(modeText()));
		});
		add(buttonMode, rowX, y, rowWidth);
		y += IGui.SQUARE_SIZE + 4;

		fieldCount = new TextFieldWidgetExtension(0, 0, 60, IGui.SQUARE_SIZE, 4, TextCase.DEFAULT, "[^\\d]", "1");
		fieldCount.setText2(String.valueOf(access().mtr4a$getRepeatCount()));
		add(fieldCount, rowX, y, 60);
		y += IGui.SQUARE_SIZE + 4;

		fieldEndTime = new TextFieldWidgetExtension(0, 0, 70, IGui.SQUARE_SIZE, 5, TextCase.DEFAULT, "[^\\d:]", "HH:mm");
		final int endMinute = access().mtr4a$getRepeatEndMinute();
		fieldEndTime.setText2(endMinute < 0 ? "" : String.format("%02d:%02d", endMinute / 60, endMinute % 60));
		add(fieldEndTime, rowX, y, 70);
		y += IGui.SQUARE_SIZE + 4;

		buttonAccumulate = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, accumulateText(), button -> {
			access().mtr4a$setRepeatAccumulateDelay(!access().mtr4a$isRepeatAccumulateDelay());
			buttonAccumulate.setMessage2(Text.cast(accumulateText()));
		});
		add(buttonAccumulate, rowX, y, rowWidth);
		y += IGui.SQUARE_SIZE + 4;

		headwayButtonWidth = rowWidth - 130;
		headwayY = y;
		buttonHeadway = new ButtonWidgetExtension(0, 0, headwayButtonWidth, IGui.SQUARE_SIZE, headwayText(), button -> {
			if (access().mtr4a$getRepeatHeadwaySeconds() > 0) {
				access().mtr4a$setRepeatHeadwaySeconds(0);
			} else {
				access().mtr4a$setRepeatHeadwaySeconds(Math.max(1, parseSeconds(fieldHeadway.getText2())));
			}
			fieldHeadway.setText2(String.valueOf(access().mtr4a$getRepeatHeadwaySeconds()));
			buttonHeadway.setMessage2(Text.cast(headwayText()));
		});
		add(buttonHeadway, rowX, y, headwayButtonWidth);
		fieldHeadway = new TextFieldWidgetExtension(0, 0, 60, IGui.SQUARE_SIZE, 4, TextCase.DEFAULT, "[^\\d]", "0");
		fieldHeadway.setText2(String.valueOf(access().mtr4a$getRepeatHeadwaySeconds()));
		add(fieldHeadway, rowX + rowWidth - 60, y, 60);
		y += IGui.SQUARE_SIZE + 8;

		buttonDone = new ButtonWidgetExtension(0, 0, rowWidth, IGui.SQUARE_SIZE, I18n.text("mtr4a.gui.repeat_done"), button -> onClose2());
		add(buttonDone, rowX, y, rowWidth);
	}

	private void add(ButtonWidgetExtension widget, int x, int y, int width) {
		IDrawing.setPositionAndWidth(widget, x, y, width);
		((ScreenExtension) (Object) this).addChild(new ClickableWidget(widget));
	}

	private void add(TextFieldWidgetExtension widget, int x, int y, int width) {
		IDrawing.setPositionAndWidth(widget, x, y, width);
		((ScreenExtension) (Object) this).addChild(new ClickableWidget(widget));
	}

	private org.mtr.mapping.holder.MutableText modeText() {
		final int mode = access().mtr4a$getRepeatMode();
		return I18n.text(mode == 1 ? "mtr4a.gui.repeat_mode_count" : mode == 2 ? "mtr4a.gui.repeat_mode_until" : "mtr4a.gui.repeat_mode_forever");
	}

	private org.mtr.mapping.holder.MutableText accumulateText() {
		return I18n.text(access().mtr4a$isRepeatAccumulateDelay() ? "mtr4a.gui.repeat_accumulate_on" : "mtr4a.gui.repeat_accumulate_off");
	}

	private org.mtr.mapping.holder.MutableText headwayText() {
		return I18n.text(access().mtr4a$getRepeatHeadwaySeconds() > 0 ? "mtr4a.gui.repeat_headway_on" : "mtr4a.gui.repeat_headway_off");
	}

	private static int parseSeconds(String text) {
		try {
			return Math.max(0, Math.min(3600, Integer.parseInt(text.trim())));
		} catch (Throwable ignored) {
			return 0;
		}
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		super.render(graphicsHolder, mouseX, mouseY, delta);
		graphicsHolder.drawText(I18n.text("mtr4a.gui.repeat_settings_title"), rowX, IGui.SQUARE_SIZE, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(I18n.text("mtr4a.gui.repeat_count_label"), rowX + 70, IGui.SQUARE_SIZE * 2 + IGui.SQUARE_SIZE + 8, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(I18n.text("mtr4a.gui.repeat_end_time_label"), rowX + 80, IGui.SQUARE_SIZE * 2 + (IGui.SQUARE_SIZE + 4) * 2 + 8, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(I18n.text("mtr4a.gui.repeat_headway_seconds_label"), rowX + headwayButtonWidth + 6 + GraphicsHolder.getTextWidth("间间"), headwayY + 6, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		graphicsHolder.drawText(I18n.text("mtr4a.gui.repeat_settings_note"), rowX, IGui.SQUARE_SIZE * 2 + (IGui.SQUARE_SIZE + 4) * 5 + 30, IGui.ARGB_LIGHT_GRAY, false, GraphicsHolder.getDefaultLight());
	}

	@Override
	public void onClose2() {
		try {
			final DepotRepeatAccess repeat = access();

			final String countText = fieldCount == null ? "" : fieldCount.getText2().trim();
			if (!countText.isEmpty()) {
				try {
					repeat.mtr4a$setRepeatCount(Integer.parseInt(countText));
				} catch (Throwable ignored) {
				}
			}

			if (fieldEndTime != null) {
				final String timeText = fieldEndTime.getText2().trim();
				if (timeText.isEmpty()) {
					repeat.mtr4a$setRepeatEndMinute(-1);
				} else {
					final String[] parts = timeText.split(":");
					try {
						final int hour = parts.length > 0 ? Integer.parseInt(parts[0].trim()) : -1;
						final int minute = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;
						if (hour >= 0 && hour < 24 && minute >= 0 && minute < 60) {
							repeat.mtr4a$setRepeatEndMinute(hour * 60 + minute);
						}
					} catch (Throwable ignored) {
					}
				}
			}

			if (fieldHeadway != null) {
				repeat.mtr4a$setRepeatHeadwaySeconds(parseSeconds(fieldHeadway.getText2()));
			}

			try {
				org.mtr.mod.InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getInstance()).addDepot(depot)));
			} catch (Throwable throwable) {
				System.out.println("[MTR4A] 重复车场设置提交失败: " + throwable);
			}
		} catch (Throwable ignored) {
		}
		super.onClose2();
	}
}
