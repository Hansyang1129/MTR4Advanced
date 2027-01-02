package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.DepotRepeatAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleExtraDataAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleSchemaAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.time.LocalTime;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「重复车场指令」扩展设置（1.2.3）的运行时逻辑：
 *
 * <ul>
 *   <li>循环模式：永久（原版默认）/ 循环次数 / 循环至现实时间结束 → 完成当前圈后回库（simulateInDepot）</li>
 *   <li>累加延误：关 = 每圈 wrap 后把 deviation 归零（重设 sidingDepartureTime）；开 = 原版</li>
 *   <li>保持间隔：停站发车前，若距本站上一班实际发车时间不足设定秒数 → 取消这次 startUp，继续停站等待</li>
 * </ul>
 */
@Mixin(Vehicle.class)
public class VehicleRepeatMixin {

	@Shadow
	@Final
	private Siding siding;

	@Shadow
	@Final
	private boolean isClientside;

	@Unique
	private double mtr4a$lastProgress = -1;

	@Unique
	private int mtr4a$loopCount;

	/** 车站上一次实际发车时间（data.getCurrentMillis()），key = depotId + ":" + platformId */
	@Unique
	private static final ConcurrentHashMap<String, Long> MTR4A_LAST_DEPARTURE = new ConcurrentHashMap<>();

	@Inject(method = "simulate", at = @At("TAIL"))
	private void mtr4a$afterSimulate(long millisElapsed, ObjectArrayList<?> vehiclePositions, Long2ObjectOpenHashMap<?> vehicleTimesAlongRoute, CallbackInfo callbackInfo) {
		try {
			if (isClientside || siding == null) {
				return;
			}
			final double progress = ((VehicleSchemaAccess) (Object) this).mtr4a$getRailProgress();
			final long repeatIndex2 = ((VehicleExtraDataAccess) (Object) ((Vehicle) (Object) this).vehicleExtraData).mtr4a$invokeGetRepeatIndex2();
			final double totalDistance = ((VehicleExtraDataAccess) (Object) ((Vehicle) (Object) this).vehicleExtraData).mtr4a$invokeGetTotalDistance();

			// 一圈结束：railProgress 从 totalDistance 附近跳回主线路起点
			if (repeatIndex2 > 0 && mtr4a$lastProgress >= totalDistance - 10 && progress < mtr4a$lastProgress - 1 && progress < totalDistance) {
				mtr4a$loopCount++;
				final Object area = siding.area;
				if (area instanceof Depot && ((Depot) area).getRepeatInfinitely()) {
					final DepotRepeatAccess repeat = (DepotRepeatAccess) area;
					final int mode = repeat.mtr4a$getRepeatMode();
					final boolean finish = (mode == 1 && mtr4a$loopCount >= repeat.mtr4a$getRepeatCount())
							|| (mode == 2 && mtr4a$afterEndTime(repeat.mtr4a$getRepeatEndMinute()));
					if (finish) {
						mtr4a$loopCount = 0;
						((VehicleAccess) (Object) this).mtr4a$invokeSimulateInDepot();
						mtr4a$lastProgress = ((VehicleSchemaAccess) (Object) this).mtr4a$getRailProgress();
						return;
					}
					if (!repeat.mtr4a$isRepeatAccumulateDelay()) {
						final long now = ((VehicleAccess) (Object) this).mtr4a$getData().getCurrentMillis();
						final long along = ((VehicleAccess) (Object) this).mtr4a$invokeGetTimeAlongRoute(progress);
						((VehicleAccess) (Object) this).mtr4a$setSidingDepartureTime(now - along);
						((VehicleAccess) (Object) this).mtr4a$invokeUpdateDeviation();
					}
				}
			}
			mtr4a$lastProgress = ((VehicleSchemaAccess) (Object) this).mtr4a$getRailProgress();
		} catch (Throwable ignored) {
		}
	}

	@Inject(method = "startUp", at = @At("HEAD"), cancellable = true)
	private void mtr4a$beforeStartUp(long newDepartureIndex, long newSidingDepartureTime, CallbackInfo callbackInfo) {
		try {
			if (isClientside || siding == null) {
				return;
			}
			final Object area = siding.area;
			if (!(area instanceof Depot) || !((Depot) area).getRepeatInfinitely()) {
				return;
			}
			final Vehicle self = (Vehicle) (Object) this;
			final boolean onRoute = self.getIsOnRoute();
			if (!onRoute) {
				// 从车厂出发 = 新的一轮（重置圈数）
				mtr4a$loopCount = 0;
			}
			final DepotRepeatAccess repeat = (DepotRepeatAccess) area;

			// 循环至结束时间：到点后不再从车厂发车（已经在路上的车跑完当前圈后，在 wrap 处回库）
			if (repeat.mtr4a$getRepeatMode() == 2 && !onRoute && mtr4a$afterEndTime(repeat.mtr4a$getRepeatEndMinute())) {
				callbackInfo.cancel();
				return;
			}

			final int headwaySeconds = repeat.mtr4a$getRepeatHeadwaySeconds();
			if (headwaySeconds <= 0 || !onRoute) {
				return;
			}

			final long platformId = mtr4a$stopPlatformId();
			if (platformId == 0) {
				return;
			}
			final long now = ((VehicleAccess) (Object) this).mtr4a$getData().getCurrentMillis();
			final String key = ((Depot) area).getId() + ":" + platformId;
			final Long last = MTR4A_LAST_DEPARTURE.get(key);
			if (last != null && now >= last && now - last < headwaySeconds * 1000L) {
				callbackInfo.cancel();
				return;
			}
			MTR4A_LAST_DEPARTURE.put(key, now);
		} catch (Throwable ignored) {
		}
	}

	@Unique
	private long mtr4a$stopPlatformId() {
		try {
			final ObjectImmutableList<PathData> path = ((Vehicle) (Object) this).vehicleExtraData.immutablePath;
			final double progress = ((VehicleSchemaAccess) (Object) this).mtr4a$getRailProgress();
			if (path == null || path.isEmpty()) {
				return 0;
			}
			final int index = Utilities.getIndexFromConditionalList(path, progress);
			if (index <= 0 || index >= path.size()) {
				return 0;
			}
			final PathData previous = path.get(index - 1);
			if (previous.getDwellTime() <= 0) {
				return 0;
			}
			return previous.getSavedRailBaseId();
		} catch (Throwable ignored) {
			return 0;
		}
	}

	@Unique
	private static boolean mtr4a$afterEndTime(int endMinute) {
		if (endMinute < 0) {
			return false;
		}
		final LocalTime now = LocalTime.now();
		return now.getHour() * 60 + now.getMinute() >= endMinute;
	}
}
