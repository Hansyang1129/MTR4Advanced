package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.RoutePlatformRegistry;
import cn.nansai.mtr4advanced.api.RoutePlatformDoorAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleExtraDataAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleSchemaAccess;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 按「交路 × 站台」的设置控制停站行为：
 *
 * <ul>
 *   <li>停站时间：覆盖这一站的总停站毫秒（-1 = 用默认）</li>
 *   <li>延迟开门：到站后不足 N 秒不开门</li>
 *   <li>提前关门：发车前 N 秒就关门（停站时间不变）</li>
 *   <li>技术停车：这一站完全不开门</li>
 * </ul>
 *
 * <p>MTR 在 simulateStopped 的「停稳在站台」分支里：<br>
 * <code>currentPathData = immutablePath.get(currentIndex - 1)</code>（停站那一小段）<br>
 * <code>totalDwellMillis = currentPathData.getDwellTime()</code> → 我们在这里换成覆盖值；<br>
 * 车门则是在 <code>elapsedDwellTime &lt; doorCloseTime</code> 时调 openDoors → 我们在这里接管。</p>
 */
@Mixin(Vehicle.class)
public abstract class VehicleDoorMixin {

	@Unique
	private int mtr4a$currentIndex;

	@Inject(method = "simulateStopped", at = @At("HEAD"))
	private void mtr4a$captureIndex(long millisElapsed, ObjectArrayList vehiclePositions, int currentIndex, CallbackInfo callbackInfo) {
		mtr4a$currentIndex = currentIndex;
	}

	/**
	 * 停站时间覆盖。
	 *
	 * <p>目标的是 simulateStopped 里第一次 PathData#getDwellTime 调用
	 * （即 totalDwellMillis = currentPathData.getDwellTime() 那一处）。</p>
	 */
	@Redirect(method = "simulateStopped", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getDwellTime()J", ordinal = 0))
	private long mtr4a$overrideDwellTime(PathData pathData) {
		return mtr4a$effectiveDwellMillis(pathData);
	}

	/** 停站时间的最终取值：有覆盖用覆盖（毫秒），否则用原版 */
	@Unique
	private long mtr4a$effectiveDwellMillis(PathData pathData) {
		try {
			final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(((Vehicle) (Object) this).vehicleExtraData.getThisRouteId(), pathData.getSavedRailBaseId());
			if (settings != null && settings.mtr4a$getDwellTimeSeconds() >= 0) {
				return settings.mtr4a$getDwellTimeSeconds() * 1000L;
			}
		} catch (Throwable ignored) {
			// 出错就退回原版
		}
		return pathData.getDwellTime();
	}

	@Redirect(method = "simulateStopped", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/VehicleExtraData;openDoors()V"))
	private void mtr4a$openDoors(VehicleExtraData vehicleExtraData) {
		boolean doorOpened = false;
		try {
			final PathData stopPathData = mtr4a$stopPathData();
			if (stopPathData != null) {
				final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(((Vehicle) (Object) this).vehicleExtraData.getThisRouteId(), stopPathData.getSavedRailBaseId());
				if (settings != null) {
					if (settings.mtr4a$isTechnicalStop()) {
						return;
					}
					final long elapsed = ((VehicleSchemaAccess) (Object) this).mtr4a$getElapsedDwellTime();
					final long totalDwell = mtr4a$effectiveDwell(stopPathData, settings);
					final long closeEarlyMillis = settings.mtr4a$getDoorCloseEarlySeconds() * 1000L;
					if (closeEarlyMillis > 0 && totalDwell > 0 && elapsed >= totalDwell - closeEarlyMillis) {
						((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeCloseDoors();
						return;
					}
					if (elapsed < settings.mtr4a$getDoorDelaySeconds() * 1000L) {
						return;
					}
				}
			}
			doorOpened = true;
		} catch (Throwable ignored) {
			// 出错就退回原版行为
		}
		if (doorOpened) {
			((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeOpenDoors();
		}
	}

	/**
	 * 「下一站是哪」的判断里也用它：`setNextStoppingIndex` 用 `pathData.getDwellTime() > 0` 筛下一站，
	 * 覆盖为 0 时这一站会被跳过 —— 这样 0 才是真正的「不停车通过」，而不是停下来再走。
	 */
	@Redirect(method = "setNextStoppingIndex", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getDwellTime()J"))
	private long mtr4a$overrideDwellNextStop(PathData pathData) {
		return mtr4a$effectiveDwellMillis(pathData);
	}

	/** 连续运行模式（continuousMovement）里开门的判断也读 dwell */
	@Redirect(method = "simulateMoving", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getDwellTime()J"))
	private long mtr4a$overrideDwellMoving(PathData pathData) {
		return mtr4a$effectiveDwellMillis(pathData);
	}

	/** 停站那一小段：正常模式是 currentIndex - 1（dwell &gt; 0 的那条），兜底用 currentIndex */
	@Unique
	private PathData mtr4a$stopPathData() {
		final Vehicle self = (Vehicle) (Object) this;
		final PathData previous = mtr4a$currentIndex <= 0 ? null : Utilities.getElement(self.vehicleExtraData.immutablePath, mtr4a$currentIndex - 1);
		if (previous != null && previous.getDwellTime() > 0) {
			return previous;
		}
		return Utilities.getElement(self.vehicleExtraData.immutablePath, mtr4a$currentIndex);
	}

	@Unique
	private static long mtr4a$effectiveDwell(PathData pathData, RoutePlatformDoorAccess settings) {
		try {
			if (settings.mtr4a$getDwellTimeSeconds() >= 0) {
				return settings.mtr4a$getDwellTimeSeconds() * 1000L;
			}
		} catch (Throwable ignored) {
		}
		return pathData.getDwellTime();
	}
}
