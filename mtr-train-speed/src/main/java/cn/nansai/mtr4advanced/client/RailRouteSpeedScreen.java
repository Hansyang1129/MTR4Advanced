package cn.nansai.mtr4advanced.client;

import cn.nansai.mtr4advanced.I18n;
import cn.nansai.mtr4advanced.RailSpeedLevels;
import cn.nansai.mtr4advanced.net.PacketRailSpeedSet;
import org.mtr.core.data.Rail;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.screen.MTRScreenBase;

/**
 * 「按交路限速」：只列出经过当前轨道的交路（列表与保存都由服务端提供 / 执行）。
 *
 * <p>客户端不再持有或回写 Route；打开界面发一条 list 请求，改限速发一条 set 请求，
 * 服务端在自己的交路对象上只改「交路×轨道限速」map，并回传最新列表。</p>
 */
public class RailRouteSpeedScreen extends MTRScreenBase {

	private static final int OFFSCREEN = -1000;

	private final Rail rail;
	private final ScreenExtension previousScreen;
	private final String railHexId;
	private final ObjectArrayList<PacketRailSpeedSet.Entry> entries = new ObjectArrayList<>();
	private final ObjectArrayList<ButtonWidgetExtension> buttons = new ObjectArrayList<>();
	private ButtonWidgetExtension[] optionButtons;
	private int openIndex = -1;
	private int dropdownY = 0;
	private int nameWidth = IGui.SQUARE_SIZE * 8;
	private int buttonX = IGui.SQUARE_SIZE * 9;
	private final int buttonWidth = IGui.SQUARE_SIZE * 8;
	private long seenVersion;

	public RailRouteSpeedScreen(Rail rail, ScreenExtension previousScreenExtension) {
		super(previousScreenExtension);
		this.rail = rail;
		this.previousScreen = previousScreenExtension;
		this.railHexId = rail == null ? "" : rail.getHexId();
		syncFromCache();
		if (!railHexId.equals(PacketRailSpeedSet.lastRail)) {
			PacketRailSpeedSet.requestList(railHexId);
		}
	}

	private void syncFromCache() {
		entries.clear();
		if (railHexId.equals(PacketRailSpeedSet.lastRail)) {
			entries.addAll(PacketRailSpeedSet.entries);
		}
		seenVersion = PacketRailSpeedSet.version;
		int longest = 0;
		for (final PacketRailSpeedSet.Entry entry : entries) {
			longest = Math.max(longest, GraphicsHolder.getTextWidth(entry.name));
		}
		nameWidth = Math.max(IGui.SQUARE_SIZE * 8, Math.min(longest + IGui.TEXT_PADDING * 2, IGui.SQUARE_SIZE * 14));
		buttonX = IGui.SQUARE_SIZE + nameWidth;
	}

	@Override
	protected void init2() {
		super.init2();
		buttons.clear();
		openIndex = -1;
		for (int i = 0; i < entries.size(); i++) {
			final int index = i;
			final int y = rowY(i);
			final ButtonWidgetExtension button = new ButtonWidgetExtension(0, 0, buttonWidth, IGui.SQUARE_SIZE, speedText(index), b -> toggleDropdown(index));
			IDrawing.setPositionAndWidth(button, buttonX, y, buttonWidth);
			((ScreenExtension) (Object) this).addChild(new ClickableWidget(button));
			buttons.add(button);
		}
		final int[] levels = RailSpeedLevels.LEVELS;
		optionButtons = new ButtonWidgetExtension[levels.length + 1];
		for (int k = 0; k < optionButtons.length; k++) {
			final int optionValue = k == 0 ? -1 : levels[k - 1];
			optionButtons[k] = new ButtonWidgetExtension(0, 0, buttonWidth, IGui.SQUARE_SIZE, optionText(optionValue), b -> chooseOption(optionValue));
			IDrawing.setPositionAndWidth(optionButtons[k], buttonX, OFFSCREEN, buttonWidth);
			((ScreenExtension) (Object) this).addChild(new ClickableWidget(optionButtons[k]));
		}
	}

	private static int rowY(int index) {
		return IGui.SQUARE_SIZE * 3 + index * (IGui.SQUARE_SIZE + 4);
	}

	private void toggleDropdown(int index) {
		if (openIndex == index) {
			closeDropdown();
			return;
		}
		openIndex = index;
		int y0 = rowY(index);
		final int listHeight = optionButtons.length * IGui.SQUARE_SIZE;
		if (y0 + listHeight > MinecraftClient.getInstance().getWindow().getScaledHeight() - 4) {
			y0 = Math.max(4, y0 + IGui.SQUARE_SIZE - listHeight);
		}
		dropdownY = y0;
		for (int k = 0; k < optionButtons.length; k++) {
			IDrawing.setPositionAndWidth(optionButtons[k], dropdownX(), y0 + k * IGui.SQUARE_SIZE, buttonWidth);
			optionButtons[k].setMessage2(Text.cast(optionText(k == 0 ? -1 : RailSpeedLevels.LEVELS[k - 1])));
		}
	}

	private int dropdownX() {
		return buttonX + buttonWidth + 4;
	}

	private void closeDropdown() {
		openIndex = -1;
		if (optionButtons == null) {
			return;
		}
		for (final ButtonWidgetExtension optionButton : optionButtons) {
			IDrawing.setPositionAndWidth(optionButton, dropdownX(), OFFSCREEN, buttonWidth);
		}
	}

	private void chooseOption(int optionValue) {
		if (openIndex < 0 || openIndex >= entries.size()) {
			return;
		}
		final PacketRailSpeedSet.Entry entry = entries.get(openIndex);
		closeDropdown();
		// 只提交 (轨道, 交路 id, 限速)；由服务端修改并回传最新列表
		PacketRailSpeedSet.setSpeed(railHexId, entry.id, optionValue);
	}

	@Override
	public void tick2() {
		super.tick2();
		if (PacketRailSpeedSet.version != seenVersion && railHexId.equals(PacketRailSpeedSet.lastRail)) {
			seenVersion = PacketRailSpeedSet.version;
			syncFromCache();
			// 服务端回了新列表：重开本界面刷新全部行
			MinecraftClient.getInstance().openScreen(new Screen(new RailRouteSpeedScreen(rail, previousScreen)));
		}
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		if (openIndex >= 0 && optionButtons != null) {
			try {
				final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
				guiDrawing.beginDrawingRectangle();
				guiDrawing.drawRectangle(dropdownX() - 2, dropdownY - 2, dropdownX() + buttonWidth + 2, dropdownY + optionButtons.length * IGui.SQUARE_SIZE + 2, 0xE0101010);
				guiDrawing.finishDrawingRectangle();
			} catch (Throwable ignored) {
			}
		}
		super.render(graphicsHolder, mouseX, mouseY, delta);
		graphicsHolder.drawText(I18n.text("mtr4a.gui.rail_route_speed_title"), IGui.SQUARE_SIZE, IGui.SQUARE_SIZE, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		if (entries.isEmpty()) {
			graphicsHolder.drawText(I18n.text("mtr4a.gui.rail_route_empty"), IGui.SQUARE_SIZE, IGui.SQUARE_SIZE * 3, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
			return;
		}
		for (int i = 0; i < entries.size(); i++) {
			final int y = rowY(i);
			graphicsHolder.drawText(TextHelper.literal(fitName(entries.get(i).name)), IGui.TEXT_PADDING, y + IGui.TEXT_PADDING, IGui.ARGB_BLACK + entries.get(i).color, false, GraphicsHolder.getDefaultLight());
		}
	}

	private String fitName(String name) {
		final int maxWidth = Math.max(IGui.SQUARE_SIZE * 4, nameWidth - IGui.TEXT_PADDING * 2);
		if (GraphicsHolder.getTextWidth(name) <= maxWidth) {
			return name;
		}
		String shortened = name;
		while (shortened.length() > 1 && GraphicsHolder.getTextWidth(shortened + "…") > maxWidth) {
			shortened = shortened.substring(0, shortened.length() - 1);
		}
		return shortened + "…";
	}

	private org.mtr.mapping.holder.MutableText speedText(int index) {
		final int value = entries.get(index).kilometersPerHour;
		if (value < 0) {
			return I18n.text("mtr4a.gui.rail_route_follow");
		}
		return I18n.text("mtr4a.gui.rail_route_value", value);
	}

	private org.mtr.mapping.holder.MutableText optionText(int value) {
		if (value < 0) {
			return I18n.text("mtr4a.gui.rail_route_follow");
		}
		return TextHelper.literal(value + " km/h");
	}
}
