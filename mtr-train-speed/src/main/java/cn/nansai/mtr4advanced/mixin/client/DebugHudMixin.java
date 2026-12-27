package cn.nansai.mtr4advanced.mixin.client;

import cn.nansai.mtr4advanced.Config;
import cn.nansai.mtr4advanced.SpeedLogic;
import cn.nansai.mtr4advanced.client.DrivingAssist;
import cn.nansai.mtr4advanced.mixin.access.VehicleAccess;
import org.mtr.core.data.PathData;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Window;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.VehicleRidingMovement;
import org.mtr.mod.data.IGui;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.DrivingGuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 调试 HUD（配置 debug-hud=true 开启，默认关）：右下角显示当前乘坐列车的
 * target / railLimit / occupiedMin / cap / deviation / powerLevel。
 *
 * <p>两个坑（1.2.0 第一次实现踩过）：</p>
 * <ul>
 *   <li>DrivingGuiRenderer.render 是静态方法 → 回调必须也是 static，否则 Mixin 应用失败；</li>
 *   <li>MTR 每帧 render 完会把 vehicle 置 null（下一帧如果还没 simulate 就取不到），
 *       所以自己记住最后一次见到的乘坐车辆，并用 isRiding 判断玩家是否仍在车上。</li>
 * </ul>
 */
@Mixin(DrivingGuiRenderer.class)
public class DebugHudMixin {

	@Shadow
	private static VehicleExtension vehicle;

	@Unique
	private static VehicleExtension mtr4a$lastVehicle;

	@Inject(method = "render", at = @At("HEAD"))
	private static void mtr4a$renderDebugHud(GraphicsHolder graphicsHolder, CallbackInfo callbackInfo) {
		try {
			if (vehicle != null) {
				mtr4a$lastVehicle = vehicle;
			}
			Config.load();
			final VehicleExtension v = mtr4a$lastVehicle;
			if (v == null || !VehicleRidingMovement.isRiding(v.getId())) {
				return;
			}
			// 手动驾驶辅助：停车对标评分（不受 HUD 开关影响，自身有 hud-stopping-score 配置）
			DrivingAssist.onFrame(v);
			if (!Config.debugHud) {
				return;
			}
			final MinecraftClient mc = MinecraftClient.getInstance();
			if (mc.getCurrentScreenMapped() != null && !mc.getCurrentScreenMapped().getTitle().data.toString().contains("chat_screen.title")) {
				return;
			}

			final Window window = mc.getWindow();
			final PathData head = SpeedLogic.getHeadPathData(v);
			final double railLimit = head == null ? 0 : head.getSpeedLimitMetersPerMillisecond();
			// target = 参考曲线此刻该跑多快（按 P/B 参考档位；只读，不影响实际行车，不含晚点增益）
			final double target = DrivingAssist.getReferenceTargetMetersPerMillisecond(v);
			final double occupiedMin = SpeedLogic.getOccupiedMinimumSpeedLimit(v, railLimit);
			final double cap = SpeedLogic.getTrainMaxSpeedMetersPerMillisecond(v);
			final long deviation = ((VehicleAccess) (Object) v).mtr4a$getDeviation();
			final int power = v.vehicleExtraData.getPowerLevel();

			final String[] lines = {
					"target P" + Config.hudPowerNotch + "B" + Config.hudBrakeNotch + " " + kmh(target),
					"railLimit   " + kmh(railLimit),
					"occupiedMin " + kmh(occupiedMin),
					"cap         " + (cap == Double.MAX_VALUE ? "unlimited" : kmh(cap)),
					"deviation   " + String.format("%+.1f s", deviation / 1000.0),
					"power       " + power
			};
			final boolean drivingHud = VehicleRidingMovement.getValidHoldingKey(v.vehicleExtraData.getDepotId()) != null;
			final int rightMargin = drivingHud ? (96 + 16 + 8) : 4;
			final int xRight = window.getScaledWidth() - rightMargin;
			final int lineHeight = 10;
			int y = window.getScaledHeight() - 4 - lines.length * lineHeight;
			for (String line : lines) {
				graphicsHolder.drawText(TextHelper.literal(line), xRight - GraphicsHolder.getTextWidth(line), y, IGui.ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
				y += lineHeight;
			}
		} catch (Throwable ignored) {
		}
	}

	private static String kmh(double metersPerMillisecond) {
		return String.format("%.1f km/h", metersPerMillisecond * 3600.0);
	}
}
