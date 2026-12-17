package cn.nansai.mtr4advanced.mixin.client;

import cn.nansai.mtr4advanced.I18n;
import cn.nansai.mtr4advanced.api.VehicleSkipAnnounceAccess;
import cn.nansai.mtr4advanced.client.AnnounceState;
import cn.nansai.mtr4advanced.mixin.access.PersistentVehicleDataAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleSchemaAccess;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.VehicleRidingMovement;
import org.mtr.mod.data.VehicleExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 跳过停站时补一条播报：「由于晚点，本次列车不停靠 X」。
 *
 * <p>复用 MTR 自己的 {@link IDrawing#narrateOrAnnounce(String, ObjectArrayList)}，
 * 所以 TTS 与聊天栏播报都走 MTR 客户端的开关，不需要另接一套语音。</p>
 *
 * <p>状态按车辆 id 存在 {@link AnnounceState} 的静态表里 —— 不能放实例字段：
 * MTR 客户端每次收到 VehicleUpdate 都会删掉并重建 VehicleExtension，
 * 实例字段会清零，导致同一个站反复播报（刷屏）。</p>
 */
@Mixin(VehicleExtension.class)
public class VehicleExtensionMixin {

	/** 本实例已经处理过的 skipUntil（实例每次更新会被重建，所以配合静态计数用） */
	@org.spongepowered.asm.mixin.Unique
	private double mtr4a$announceSeenFor;

	@Inject(method = "simulate", at = @At("HEAD"))
	private void mtr4a$announceSkipLate(long millisElapsed, CallbackInfo callbackInfo) {
		try {
			final VehicleExtension self = (VehicleExtension) (Object) this;
			final double skipUntil = ((VehicleSkipAnnounceAccess) self.vehicleExtraData).mtr4a$getSkipUntil();
			final long vehicleId = self.getId();
			if (skipUntil <= 0) {
				mtr4a$announceSeenFor = 0;
				AnnounceState.reset(vehicleId);
				return;
			}
			final VehicleSchemaAccess schema = (VehicleSchemaAccess) self;
			final double railProgress = schema.mtr4a$getRailProgress();

			if (railProgress > skipUntil + 0.5) {
				// 已驶过被跳过的站台：MTR 的播报触发点只在车门打开时更新，跳过站不开门 →
				// 下一站的播报触发点会停在身后、永远不触发。这里按同样的公式（站尾 + 1.5 车长）补上。
				if (AnnounceState.markPatched(vehicleId, skipUntil)) {
					final double wanted = skipUntil + self.vehicleExtraData.getTotalVehicleLength() * 1.5;
					final PersistentVehicleDataAccess persistent = (PersistentVehicleDataAccess) (Object) self.persistentVehicleData;
					if (persistent.mtr4a$getNextAnnouncementRailProgress() < wanted) {
						persistent.mtr4a$setNextAnnouncementRailProgress(wanted);
					}
				}
				mtr4a$announceSeenFor = 0;
				AnnounceState.reset(vehicleId);
				return;
			}

			// 发车之后、还没驶过被跳过的站台才播「不停靠」
			if (schema.mtr4a$getSpeed() <= 0) {
				return;
			}
			// 只向正在乘坐辆车的玩家播报（MTR 自己的到站播报也在 isRiding 分支内）—— 否则客户端会替所有列车播报
			if (!VehicleRidingMovement.isRiding(vehicleId)) {
				return;
			}
			// 已经到被跳过站台跟前（或越过 0.5m 容差带）时不再播报：
			// 此时 nextStationName 已切到下一站（往往是必停站），继续播报会报错站名
			if (railProgress > skipUntil - 1.0) {
				return;
			}
			if (mtr4a$announceSeenFor == skipUntil) {
				return;
			}
			mtr4a$announceSeenFor = skipUntil;
			if (!AnnounceState.tryAnnounce(vehicleId, skipUntil)) {
				return;
			}
			final String stationName = mtr4a$skippedStationName(self, skipUntil);
			if (stationName == null || stationName.isEmpty()) {
				return;
			}
			final MutableText text = I18n.text("mtr4a.announce.skip_late", stationName);
			IDrawing.narrateOrAnnounce(text.getString(), new ObjectArrayList<>(java.util.Collections.singletonList(text)));
		} catch (Throwable ignored) {
		}
	}

	/**
	 * 被跳过站台的名字：优先用 skipUntil 在路径里反查站台（skipUntil 就是该站台停站条目的 endDistance），
	 * 查不到再退回 nextStationName。
	 */
	@org.spongepowered.asm.mixin.Unique
	private static String mtr4a$skippedStationName(VehicleExtension vehicle, double skipUntil) {
		try {
			final org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList<org.mtr.core.data.PathData> path = vehicle.vehicleExtraData.immutablePath;
			if (path != null) {
				for (int i = 0; i < path.size(); i++) {
					final org.mtr.core.data.PathData pathData = path.get(i);
					if (pathData.getSavedRailBaseId() != 0 && Math.abs(pathData.getEndDistance() - skipUntil) < 0.01) {
						final org.mtr.core.data.Platform platform = mtr4a$findPlatform(pathData.getSavedRailBaseId());
						if (platform != null && platform.area != null) {
							final String name = platform.area.getName();
							if (name != null && !name.isEmpty()) {
								return name;
							}
						}
					}
				}
			}
		} catch (Throwable ignored) {
		}
		return vehicle.vehicleExtraData.getNextStationName();
	}

	@org.spongepowered.asm.mixin.Unique
	private static org.mtr.core.data.Platform mtr4a$findPlatform(long platformId) {
		try {
			final org.mtr.mod.client.MinecraftClientData mainData = org.mtr.mod.client.MinecraftClientData.getInstance();
			if (mainData != null) {
				final org.mtr.core.data.Platform platform = mainData.platformIdMap.get(platformId);
				if (platform != null) {
					return platform;
				}
			}
			final org.mtr.mod.client.MinecraftClientData dashboardData = org.mtr.mod.client.MinecraftClientData.getDashboardInstance();
			if (dashboardData != null) {
				return dashboardData.platformIdMap.get(platformId);
			}
		} catch (Throwable ignored) {
		}
		return null;
	}
}
