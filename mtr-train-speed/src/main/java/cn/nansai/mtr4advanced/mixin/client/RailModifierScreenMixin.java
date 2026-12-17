package cn.nansai.mtr4advanced.mixin.client;

import cn.nansai.mtr4advanced.I18n;
import cn.nansai.mtr4advanced.RailSpeedLevels;
import cn.nansai.mtr4advanced.client.RailRouteSpeedScreen;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import cn.nansai.mtr4advanced.mixin.access.RailSchemaAccess;
import org.mtr.core.data.Rail;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.screen.RailModifierScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 MTR 自己的「轨道设定」界面里加两行东西：
 *
 * <ul>
 *   <li><b>限速</b>：点按钮展开 10 个原版档位（20…300），点哪个就是哪个</li>
 *   <li><b>方向</b>：一个按钮循环 双向 → 单向 A → 单向 B</li>
 * </ul>
 *
 * <p>方向的定义（MTR）：单向不是独立标志位，而是「某个方向的原始限速为 0」——
 * 双向 {L,L}、单向 A {0,L}（与原版 isOneWay 相同）、单向 B {L,0}。
 * 只有原始字段里 0 的位置才能表达单向，所以重建 Rail 时必须显式写这两个值。</p>
 */
@Mixin(RailModifierScreen.class)
public class RailModifierScreenMixin {

	@Unique
	private static final int MTR4A_PANEL_WIDTH = IGui.SQUARE_SIZE * 6;

	@Unique
	private static final int MTR4A_OFFSCREEN = -1000;

	@Unique
	private static final int MTR4A_DIR_BOTH = 0;

	@Unique
	private static final int MTR4A_DIR_A = 1;

	@Unique
	private static final int MTR4A_DIR_B = 2;

	@Shadow
	private Rail rail;

	@Shadow
	private int xStart;

	@Unique
	private ButtonWidgetExtension mtr4a$buttonToggle;

	@Unique
	private ButtonWidgetExtension mtr4a$buttonDirection;

	@Unique
	private ButtonWidgetExtension mtr4a$buttonRouteSpeed;

	@Unique
	private ButtonWidgetExtension[] mtr4a$buttons;

	@Unique
	private MutableText mtr4a$labelSpeed;

	@Unique
	private MutableText mtr4a$labelFixed;

	@Unique
	private MutableText mtr4a$labelDirection;

	@Unique
	private int mtr4a$selectedLevel;

	@Unique
	private int mtr4a$direction;

	@Unique
	private int mtr4a$rowY;

	@Unique
	private boolean mtr4a$open;

	@Unique
	private boolean mtr4a$ready;

	@Inject(method = "init2", at = @At("TAIL"))
	private void mtr4a$init(CallbackInfo callbackInfo) {
		try {
			if (rail == null) {
				return;
			}
			mtr4a$rowY = IGui.SQUARE_SIZE * 2 + IGui.TEXT_FIELD_PADDING;
			final RailSchemaAccess access = (RailSchemaAccess) (Object) rail;
			final long raw1 = access.mtr4a$getRawSpeedLimit1();
			final long raw2 = access.mtr4a$getRawSpeedLimit2();
			mtr4a$selectedLevel = (int) Math.max(raw1, raw2);
			if (mtr4a$selectedLevel <= 0) {
				mtr4a$selectedLevel = 80;
			}
			mtr4a$direction = raw1 == 0L && raw2 > 0L ? MTR4A_DIR_A : raw1 > 0L && raw2 == 0L ? MTR4A_DIR_B : MTR4A_DIR_BOTH;
			if (!mtr4a$canEdit()) {
				return;
			}
			mtr4a$ensure();
			mtr4a$open = false;
			mtr4a$refresh();
			mtr4a$layout();
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] 限速/方向控件初始化失败（不影响游戏）: " + throwable);
		}
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void mtr4a$renderBackground(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta, CallbackInfo callbackInfo) {
		try {
			if (mtr4a$open && mtr4a$ready) {
				final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
				guiDrawing.beginDrawingRectangle();
				guiDrawing.drawRectangle(xStart - 2, mtr4a$panelTop() - 2, xStart + MTR4A_PANEL_WIDTH + 2, mtr4a$panelTop() + RailSpeedLevels.LEVELS.length * IGui.SQUARE_SIZE + 2, 0xE0101010);
				guiDrawing.finishDrawingRectangle();
			}
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] 限速下拉背景绘制失败: " + throwable);
		}
	}

	@Inject(method = "render", at = @At("TAIL"))
	private void mtr4a$renderLabel(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta, CallbackInfo callbackInfo) {
		try {
			if (rail == null) {
				return;
			}
			graphicsHolder.drawText(mtr4a$canEdit() ? mtr4a$labelSpeed : mtr4a$labelFixed, IGui.TEXT_PADDING, mtr4a$rowY + IGui.TEXT_PADDING, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] 限速标签绘制失败: " + throwable);
		}
	}

	/**
	 * 创建控件 + 每次 init2 都重新 addChild。
	 *
	 * <p>Minecraft 每次进入屏幕（包括从子界面返回）都会清空并重跑 init2，
	 * 所以「只在第一次创建时 addChild」会导致返回后按钮消失 —— 这里创建与挂载拆开。</p>
	 */
	@Unique
	private void mtr4a$ensure() {
		if (mtr4a$labelSpeed == null) {
			mtr4a$labelSpeed = I18n.text("mtr4a.gui.rail_speed_limit");
		}
		if (mtr4a$labelFixed == null) {
			mtr4a$labelFixed = I18n.text("mtr4a.gui.rail_speed_fixed");
		}
		if (mtr4a$labelDirection == null) {
			mtr4a$labelDirection = I18n.text("mtr4a.gui.rail_direction");
		}
		if (mtr4a$buttonToggle == null) {
			mtr4a$buttonToggle = new ButtonWidgetExtension(0, 0, MTR4A_PANEL_WIDTH, IGui.SQUARE_SIZE, mtr4a$toggleText(), button -> {
				mtr4a$open = !mtr4a$open;
				mtr4a$layout();
			});
		}
		IDrawing.setPositionAndWidth(mtr4a$buttonToggle, xStart, mtr4a$rowY, MTR4A_PANEL_WIDTH);
		((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonToggle));
		if (mtr4a$buttonDirection == null) {
			mtr4a$buttonDirection = new ButtonWidgetExtension(0, 0, MTR4A_PANEL_WIDTH, IGui.SQUARE_SIZE, mtr4a$directionText(), button -> {
				mtr4a$direction = (mtr4a$direction + 1) % 3;
				mtr4a$refresh();
				mtr4a$rebuild();
			});
		}
		IDrawing.setPositionAndWidth(mtr4a$buttonDirection, xStart + MTR4A_PANEL_WIDTH + 4, mtr4a$rowY, MTR4A_PANEL_WIDTH);
		((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonDirection));
		if (mtr4a$buttonRouteSpeed == null) {
			mtr4a$buttonRouteSpeed = new ButtonWidgetExtension(0, 0, MTR4A_PANEL_WIDTH, IGui.SQUARE_SIZE, I18n.text("mtr4a.gui.rail_route_speed"), button -> {
				try {
					MinecraftClient.getInstance().openScreen(new Screen(new RailRouteSpeedScreen(rail, (ScreenExtension) (Object) this)));
				} catch (Throwable throwable) {
					System.out.println("[MTR4A] 打开按交路限速界面失败: " + throwable);
				}
			});
		}
		IDrawing.setPositionAndWidth(mtr4a$buttonRouteSpeed, xStart + (MTR4A_PANEL_WIDTH + 4) * 2, mtr4a$rowY, MTR4A_PANEL_WIDTH);
		((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonRouteSpeed));
		if (mtr4a$buttons == null) {
			mtr4a$buttons = new ButtonWidgetExtension[RailSpeedLevels.LEVELS.length];
			for (int i = 0; i < RailSpeedLevels.LEVELS.length; i++) {
				final int level = RailSpeedLevels.LEVELS[i];
				mtr4a$buttons[i] = new ButtonWidgetExtension(0, 0, MTR4A_PANEL_WIDTH, IGui.SQUARE_SIZE, TextHelper.literal(String.valueOf(level)), button -> {
					mtr4a$selectedLevel = level;
					mtr4a$open = false;
					mtr4a$refresh();
					mtr4a$layout();
					mtr4a$rebuild();
				});
			}
		}
		for (final ButtonWidgetExtension levelButton : mtr4a$buttons) {
			IDrawing.setPositionAndWidth(levelButton, xStart, MTR4A_OFFSCREEN, MTR4A_PANEL_WIDTH);
			((ScreenExtension) (Object) this).addChild(new ClickableWidget(levelButton));
		}
		mtr4a$layout();
		mtr4a$ready = true;
	}

	@Unique
	private int mtr4a$panelTop() {
		return mtr4a$rowY + IGui.SQUARE_SIZE + 2;
	}

	@Unique
	private boolean mtr4a$canEdit() {
		return !rail.isPlatform() && !rail.isSiding() && !rail.canTurnBack();
	}

	@Unique
	private MutableText mtr4a$toggleText() {
		return I18n.text("mtr4a.gui.rail_speed_open", mtr4a$selectedLevel);
	}

	@Unique
	private MutableText mtr4a$directionText() {
		switch (mtr4a$direction) {
			case MTR4A_DIR_A:
				return I18n.text("mtr4a.gui.rail_direction_a");
			case MTR4A_DIR_B:
				return I18n.text("mtr4a.gui.rail_direction_b");
			default:
				return I18n.text("mtr4a.gui.rail_direction_both");
		}
	}

	@Unique
	private void mtr4a$layout() {
		if (mtr4a$buttonToggle != null) {
			mtr4a$buttonToggle.setMessage2(Text.cast(mtr4a$toggleText()));
		}
		if (mtr4a$buttons != null) {
			for (int i = 0; i < mtr4a$buttons.length; i++) {
				final int y = mtr4a$open ? mtr4a$panelTop() + i * IGui.SQUARE_SIZE : MTR4A_OFFSCREEN;
				IDrawing.setPositionAndWidth(mtr4a$buttons[i], xStart, y, MTR4A_PANEL_WIDTH);
			}
		}
	}

	@Unique
	private void mtr4a$refresh() {
		if (mtr4a$buttonDirection != null) {
			mtr4a$buttonDirection.setMessage2(Text.cast(mtr4a$directionText()));
		}
		if (mtr4a$buttons != null) {
			for (int i = 0; i < mtr4a$buttons.length; i++) {
				final int level = RailSpeedLevels.LEVELS[i];
				mtr4a$buttons[i].setMessage2(Text.cast(TextHelper.literal(level == mtr4a$selectedLevel ? "▶ " + level : String.valueOf(level))));
			}
		}
	}

	/** 按当前的「限速 + 方向」重建这条轨道 */
	@Unique
	private void mtr4a$rebuild() {
		try {
			if (!mtr4a$canEdit()) {
				return;
			}
			final int speedLimit1;
			final int speedLimit2;
			switch (mtr4a$direction) {
				case MTR4A_DIR_A:
					speedLimit1 = 0;
					speedLimit2 = mtr4a$selectedLevel;
					break;
				case MTR4A_DIR_B:
					speedLimit1 = mtr4a$selectedLevel;
					speedLimit2 = 0;
					break;
				default:
					speedLimit1 = mtr4a$selectedLevel;
					speedLimit2 = mtr4a$selectedLevel;
			}
			RailSpeedLevels.setExplicit(speedLimit1, speedLimit2);
			try {
				final Rail newRail = Rail.copy(rail, rail.railMath.getShape(), rail.railMath.getVerticalRadius());
				org.mtr.mod.InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getInstance()).addRail(newRail)));
			} finally {
				RailSpeedLevels.clear();
			}
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] 改限速/方向失败（不影响游戏）: " + throwable);
		}
	}
}
