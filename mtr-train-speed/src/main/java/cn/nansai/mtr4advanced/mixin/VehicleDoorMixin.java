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
 * 按「交路 × 站台」的设置控制停站行为：停站时间 / 延迟开门 / 提前关门 / 技术停车。
 */
@Mixin(Vehicle.class)
public abstract class VehicleDoorMixin {

	@Unique
	private int mtr4a$currentIndex;

	@Inject(method = "simulateStopped", at = @At("HEAD"))
	private void mtr4a$captureIndex(long millisElapsed, ObjectArrayList vehiclePositions, int currentIndex, CallbackInfo callbackInfo) {
		mtr4a$currentIndex = currentIndex;
	}

	@Redirect(method = "simulateStopped", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getDwellTime()J", ordinal = 0))
	private long mtr4a$overrideDwellTime(PathData pathData) {
		return mtr4a$effectiveDwellMillis(pathData);
	}

	@Redirect(method = "setNextStoppingIndex", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getDwellTime()J"))
	private long mtr4a$overrideDwellNextStop(PathData pathData) {
		return mtr4a$effectiveDwellMillis(pathData);
	}

	@Redirect(method = "simulateMoving", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getDwellTime()J"))
	private long mtr4a$overrideDwellMoving(PathData pathData) {
		return mtr4a$effectiveDwellMillis(pathData);
	}

	@Redirect(method = "simulateStopped", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/VehicleExtraData;openDoors()V"))
	private void mtr4a$openDoors(VehicleExtraData vehicleExtraData) {
		boolean doorOpened = false;
		try {
			final PathData stopPathData = mtr4a$stopPathData();
			if (stopPathData != null) {
				final Vehicle self = (Vehicle) (Object) this;
				final long routeId = self.vehicleExtraData.getThisRouteId();
				final long platformId = stopPathData.getSavedRailBaseId();
				final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(routeId, platformId);
				final long elapsed = ((VehicleSchemaAccess) (Object) this).mtr4a$getElapsedDwellTime();

				if (settings != null) {
					final long totalDwell = mtr4a$effectiveDwell(stopPathData, settings);
					final String action;
					if (settings.mtr4a$isTechnicalStop()) {
						action = "技停→关门";
					} else if (settings.mtr4a$getDoorCloseEarlySeconds() > 0 && totalDwell > 0 && elapsed >= totalDwell - settings.mtr4a$getDoorCloseEarlySeconds() * 1000L) {
						action = "提前关门";
					} else if (elapsed < settings.mtr4a$getDoorDelaySeconds() * 1000L) {
						action = "延迟中→不开";
					} else {
						action = "正常开门";
					}
					if (!"正常开门".equals(action)) {
						((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeCloseDoors();
						return;
					}
				}
			}
			doorOpened = true;
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] 车门判定异常（退回原版）: " + throwable);
			doorOpened = true;
		}
		if (doorOpened) {
			((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeOpenDoors();
		}
	}

	@Unique
	private long mtr4a$effectiveDwellMillis(PathData pathData) {
		try {
			final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(((Vehicle) (Object) this).vehicleExtraData.getThisRouteId(), pathData.getSavedRailBaseId());
			if (settings != null && settings.mtr4a$getDwellTimeSeconds() >= 0) {
				return settings.mtr4a$getDwellTimeSeconds() * 1000L;
			}
		} catch (Throwable ignored) {
		}
		return pathData.getDwellTime();
	}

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
