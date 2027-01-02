package cn.nansai.mtr4advanced.mixin.client;

import cn.nansai.mtr4advanced.I18n;
import cn.nansai.mtr4advanced.api.DepotLateSkipAccess;
import cn.nansai.mtr4advanced.mixin.access.EditNameColorScreenBaseAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.data.NameColorDataBase;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.holder.Text;
import cn.nansai.mtr4advanced.client.DepotRepeatSettingsScreen;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mapping.mapper.ScreenExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在车厂编辑界面底部加一个三态按钮：
 * 「晚点跳过车站：传统 / 停站时 / 实时」。
 *
 * <p>值改在 Depot 对象上，界面关闭时 MTR 自己的 saveData() 会把 Depot 一起发给服务端，
 * 所以不需要额外发包。</p>
 */
@Mixin(org.mtr.mod.screen.EditDepotScreen.class)
public class EditDepotScreenMixin {

	@Shadow
	private ButtonWidgetExtension buttonInstantDeploy;

	@Shadow
	private org.mtr.mapping.mapper.CheckboxWidgetExtension checkboxRepeatIndefinitely;

	@Unique
	private ButtonWidgetExtension mtr4a$buttonLateSkip;

	@Unique
	private ButtonWidgetExtension mtr4a$buttonRepeatSettings;

	@Unique
	private int mtr4a$lateSkipMode;

	@Unique
	private boolean mtr4a$logged;

	@Inject(method = "init2", at = @At("TAIL"))
	private void mtr4a$init(CallbackInfo callbackInfo) {
		try {
			final NameColorDataBase data = ((EditNameColorScreenBaseAccess) (Object) this).mtr4a$getEditingData();
			if (!(data instanceof Depot)) {
				return;
			}
			final Depot depot = (Depot) data;
			// 去掉「永久」字样：现在是「重复车场指令」（下面还有 设置…）
			checkboxRepeatIndefinitely.setMessage2(Text.cast(I18n.text("mtr4a.gui.repeat_instructions")));
			if (mtr4a$buttonRepeatSettings == null) {
				mtr4a$buttonRepeatSettings = new ButtonWidgetExtension(0, 0, 80, 20, I18n.text("mtr4a.gui.repeat_settings"), button -> MinecraftClient.getInstance().openScreen(new Screen(new DepotRepeatSettingsScreen(depot, (ScreenExtension) (Object) this))));
			}
			final int scaledWidthForBtn = MinecraftClient.getInstance().getWindow().getScaledWidth();
			final int rightAreaX = scaledWidthForBtn * 3 / 4;
			final int rightAreaW = scaledWidthForBtn - rightAreaX;
			if (checkboxRepeatIndefinitely != null) {
				checkboxRepeatIndefinitely.setWidth2(Math.max(80, rightAreaW - 86));
			}
			IDrawing.setPositionAndWidth(mtr4a$buttonRepeatSettings, scaledWidthForBtn - 84, checkboxRepeatIndefinitely == null ? 80 : checkboxRepeatIndefinitely.getY2(), 84);
			((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonRepeatSettings));
			if (mtr4a$buttonLateSkip == null) {
				mtr4a$lateSkipMode = ((DepotLateSkipAccess) (Object) depot).mtr4a$getLateSkipStationMode();
				mtr4a$buttonLateSkip = new ButtonWidgetExtension(0, 0, 160, 20, mtr4a$lateSkipLabel(), button -> {
					mtr4a$lateSkipMode = (mtr4a$lateSkipMode + 1) % 3;
					((DepotLateSkipAccess) (Object) depot).mtr4a$setLateSkipStationMode(mtr4a$lateSkipMode);
					mtr4a$buttonLateSkip.setMessage2(Text.cast(mtr4a$lateSkipLabel()));
				});
			}
			// 和「永久重复车辆指令」复选框同一行，靠右，宽度自适应（右侧约四分之一）
			final int scaledWidth = MinecraftClient.getInstance().getWindow().getScaledWidth();
			final int rowY = checkboxRepeatIndefinitely == null
					? (buttonInstantDeploy == null ? 80 : buttonInstantDeploy.getY2() + 20)
					: checkboxRepeatIndefinitely.getY2();
			final int width = Math.max(140, scaledWidth / 4);
			final int x = scaledWidth - width;
			final int y = rowY + IGui.SQUARE_SIZE + 4; // 下面一行，避开「设置…」按钮
			mtr4a$buttonLateSkip.setWidth2(width);
			mtr4a$buttonLateSkip.setX2(x);
			mtr4a$buttonLateSkip.setY2(y);
			((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonLateSkip));
			if (!mtr4a$logged) {
				mtr4a$logged = true;
	
			}
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] 车厂界面按钮初始化失败: " + throwable);
		}
	}

	@Unique
	private org.mtr.mapping.holder.MutableText mtr4a$lateSkipLabel() {
		return I18n.text(mtr4a$lateSkipMode == 1
				? "mtr4a.gui.late_skip_station_at_stop"
				: mtr4a$lateSkipMode == 2
				? "mtr4a.gui.late_skip_station_realtime"
				: "mtr4a.gui.late_skip_station_traditional");
	}
}
