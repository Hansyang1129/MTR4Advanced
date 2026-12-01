package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.RoutePlatformRegistry;
import cn.nansai.mtr4advanced.api.DepotLateSkipAccess;
import cn.nansai.mtr4advanced.api.RoutePlatformDoorAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleExtraDataAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleSchemaAccess;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Depot;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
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
 *   <li>停站时间：覆盖这一站的总停站毫秒（-1 = 用默认；0 = 通过不停车）</li>
 *   <li>晚点跳过：停站期间决定「下一站停不停」，出站后不再改判</li>
 *   <li>延迟开门 / 提前关门 / 技术停车</li>
 * </ul>
 *
 * <p><b>晚点跳过的时机</b>：在 {@code simulateStopped}（列车停稳在站台）里刷新一次晚点量，
 * 找出「下一站」并决定是否跳过，结果记在 {@code mtr4a$lateSkipPlatformId}。
 * 出站时 MTR 调 {@code setNextStoppingIndex} 会用这个结果跳过该站 —— 此时不再重新判断，
 * 因此不会出现「已经报站了又突然不停」。也不在停车/发车时调用 {@code setNextStoppingIndex} 重算，
 * 那会把 stoppingPoint 算到当前位置，导致牵引被压回 B1。</p>
 */
@Mixin(Vehicle.class)
public abstract class VehicleDoorMixin {

	@Unique
	private int mtr4a$currentIndex;

	/** 停站时定下的「下一站跳过」平台 id；0 = 不跳过 */
	@Unique
	private long mtr4a$lateSkipPlatformId;

	@Inject(method = "simulateStopped", at = @At("HEAD"))
	private void mtr4a$captureIndex(long millisElapsed, ObjectArrayList vehiclePositions, int currentIndex, CallbackInfo callbackInfo) {
		mtr4a$currentIndex = currentIndex;
		mtr4a$decideNextStop(currentIndex);
	}

	/**
	 * 车厂内清理残留的停止点。
	 *
	 * <p>之前「到站重算下一站」的构建可能把 stoppingPoint 留在列车当前位置并写进存档；
	 * 这类车一旦给牵引，就会在出发瞬间判定「已到达停止点」→ 牵引被压回 B1，永远出不了库，
	 * 只有重新寻路（重设交路）才能恢复。</p>
	 *
	 * <p>这里在车厂内把「已经落在车后面的停止点」改成总里程，等价于让 MTR 重新判定路径目标，
	 * 不需要玩家手动去重设交路。</p>
	 */
	@Inject(method = "simulateInDepot", at = @At("HEAD"))
	private void mtr4a$resetStaleStoppingPoint(CallbackInfo callbackInfo) {
		try {
			final Vehicle self = (Vehicle) (Object) this;
			final VehicleSchemaAccess schema = (VehicleSchemaAccess) (Object) this;
			final double railProgress = schema.mtr4a$getRailProgress();
			if (self.vehicleExtraData.getStoppingPoint() <= railProgress + 1) {
				((VehicleExtraDataAccess) self.vehicleExtraData).mtr4a$invokeSetStoppingPoint(((VehicleExtraDataAccess) self.vehicleExtraData).mtr4a$invokeGetTotalDistance());
			}
		} catch (Throwable ignored) {
		}
	}

	/** 停站期间定下「下一站是否跳过」：刷新晚点量 → 找下一站 → 和它的阈值比较 */
	@Unique
	private void mtr4a$decideNextStop(int currentIndex) {
		mtr4a$lateSkipPlatformId = 0;
		try {
			final Vehicle self = (Vehicle) (Object) this;
			final VehicleAccess access = (VehicleAccess) (Object) this;
			final ObjectImmutableList<PathData> path = self.vehicleExtraData.immutablePath;
			if (path == null || path.isEmpty()) {
				return;
			}
			// MTR 到站时（simulateMoving 里 railProgress 到达 stoppingPoint）已经调用过 updateDeviation()，
			// 这里直接读，不再手动刷新 —— 手动刷新会干扰 MTR 自己的晚点/停站逻辑
			final long deviation = access.mtr4a$getDeviation();
			if (deviation <= 0) {
				return;
			}
			// 只有「停站时」模式（1）才在停站期间预判；传统（0）不跳过、实时（2）交给 effectiveDwellMillis
			if (mtr4a$lateSkipMode() != 1) {
				return;
			}
			final long routeId = self.vehicleExtraData.getThisRouteId();
			for (int i = Math.max(0, currentIndex); i < path.size(); i++) {
				final PathData pathData = path.get(i);
				if (mtr4a$baseDwellMillis(pathData, routeId) <= 0) {
					continue;
				}
				final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(routeId, pathData.getSavedRailBaseId());
				if (settings != null && settings.mtr4a$getSkipLateThresholdSeconds() >= 0
						&& deviation >= settings.mtr4a$getSkipLateThresholdSeconds() * 1000L) {
					mtr4a$lateSkipPlatformId = pathData.getSavedRailBaseId();
				}
				break;
			}
		} catch (Throwable ignored) {
		}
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
				final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(((Vehicle) (Object) this).vehicleExtraData.getThisRouteId(), stopPathData.getSavedRailBaseId());
				if (settings != null) {
					if (settings.mtr4a$isTechnicalStop()) {
						((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeCloseDoors();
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
						((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeCloseDoors();
						return;
					}
				}
			}
			doorOpened = true;
		} catch (Throwable ignored) {
			doorOpened = true;
		}
		if (doorOpened) {
			((VehicleExtraDataAccess) vehicleExtraData).mtr4a$invokeOpenDoors();
		}
	}

	/** 这一段的停站时间：停站时定下的跳过 → 0；否则手动覆盖值；再否则原版 */
	@Unique
	private long mtr4a$effectiveDwellMillis(PathData pathData) {
		try {
			if (mtr4a$lateSkipPlatformId != 0 && pathData.getSavedRailBaseId() == mtr4a$lateSkipPlatformId) {
				return 0;
			}
			final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(((Vehicle) (Object) this).vehicleExtraData.getThisRouteId(), pathData.getSavedRailBaseId());
			if (settings != null) {
				final int mode = mtr4a$lateSkipMode();
				if (mode == 2) {
					// 实时模式：判定当下刷新一次晚点量再比较（广播开启时可能出现报站与停站不一致）
					final int threshold = settings.mtr4a$getSkipLateThresholdSeconds();
					if (threshold >= 0) {
						final VehicleAccess access = (VehicleAccess) (Object) this;
						try {
							access.mtr4a$invokeUpdateDeviation();
						} catch (Throwable ignored) {
						}
						if (access.mtr4a$getDeviation() >= threshold * 1000L) {
							return 0;
						}
					}
				}
				if (settings.mtr4a$getDwellTimeSeconds() >= 0) {
					return settings.mtr4a$getDwellTimeSeconds() * 1000L;
				}
			}
		} catch (Throwable ignored) {
		}
		return pathData.getDwellTime();
	}

	/** 不考虑晚点跳过时的停站时间（用于找「下一站」） */
	@Unique
	private long mtr4a$baseDwellMillis(PathData pathData, long routeId) {
		try {
			final RoutePlatformDoorAccess settings = RoutePlatformRegistry.get(routeId, pathData.getSavedRailBaseId());
			if (settings != null && settings.mtr4a$getDwellTimeSeconds() >= 0) {
				return settings.mtr4a$getDwellTimeSeconds() * 1000L;
			}
		} catch (Throwable ignored) {
		}
		return pathData.getDwellTime();
	}

	/** 这列车所在车厂的「晚点跳过车站」模式：0 传统 / 1 停站时 / 2 实时 */
	@Unique
	private int mtr4a$lateSkipMode() {
		try {
			final Siding siding = ((VehicleAccess) (Object) this).mtr4a$getSiding();
			final Depot depot = siding == null ? null : siding.area;
			return depot == null ? 0 : ((DepotLateSkipAccess) (Object) depot).mtr4a$getLateSkipStationMode();
		} catch (Throwable ignored) {
			return 0;
		}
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
