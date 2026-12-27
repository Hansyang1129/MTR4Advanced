package cn.nansai.mtr4advanced.client;

import cn.nansai.mtr4advanced.Config;
import cn.nansai.mtr4advanced.SpeedLogic;
import cn.nansai.mtr4advanced.mixin.access.VehicleSchemaAccess;
import org.mtr.core.data.PathData;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mapping.holder.ClientPlayerEntity;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.data.VehicleExtension;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 手动驾驶辅助（HUD v2）：
 *
 * <ul>
 *   <li><b>target 参考值</b>：按配置的 P/B 参考档位算出的「理论曲线此刻该跑多快」，只读，不影响实际行车。
 *       不包含晚点增益；用纯函数按 railProgress 推算，不依赖会每帧重建的实例状态。</li>
 *   <li><b>YMTR 风格停车对标评分</b>：手动驾驶到站停稳后，在聊天栏发一条 60 分对标 + 40 分时间 − 制动罚分
 *       的评分（对标 YMTR 的 sendStoppingScore）。状态按车辆 id 存静态表（VehicleExtension 每次更新会重建）。</li>
 * </ul>
 */
public final class DrivingAssist {

	private DrivingAssist() {
	}

	/** 当前时刻的理论参考速度（m/ms）：P/B 参考档位的加速曲线、制动曲线、前方更慢限速前瞻与线路限速取 min */
	public static double getReferenceTargetMetersPerMillisecond(VehicleExtension vehicle) {
		try {
			Config.load();
			if (vehicle == null || vehicle.vehicleExtraData == null) {
				return 0;
			}
			final VehicleSchemaAccess schema = (VehicleSchemaAccess) (Object) vehicle;
			final ObjectImmutableList<PathData> path = vehicle.vehicleExtraData.immutablePath;
			final PathData head = SpeedLogic.getHeadPathData(vehicle);
			if (path == null || path.isEmpty() || head == null) {
				return 0;
			}
			final double railProgress = schema.mtr4a$getRailProgress();
			final double currentLimit = head.getSpeedLimitMetersPerMillisecond();
			double limit = currentLimit;
			final double acceleration = Math.max(0, vehicle.vehicleExtraData.getAcceleration() * Config.hudPowerNotch / 5.0);
			final double deceleration = Math.max(0, vehicle.vehicleExtraData.getDeceleration() * Config.hudBrakeNotch / 5.0);
			final int headIndex = indexOf(path, railProgress);

			// 加速曲线：从上一个停站（dwellTime > 0 的路径条目）的末端算起 v² = 2·a·s
			if (acceleration > 0) {
				for (int i = Math.min(headIndex, path.size() - 1); i >= 0; i--) {
					final PathData pathData = path.get(i);
					if (pathData.getDwellTime() > 0) {
						final double travelled = railProgress - pathData.getEndDistance();
						if (travelled >= 0) {
							limit = Math.min(limit, Math.sqrt(2 * acceleration * travelled));
						}
						break;
					}
				}
			}

			// 制动曲线：到停车点（stoppingPoint）的剩余距离 v² = 2·b·d
			if (deceleration > 0) {
				final double remaining = vehicle.vehicleExtraData.getStoppingPoint() - railProgress;
				if (remaining > 0) {
					limit = Math.min(limit, Math.sqrt(2 * deceleration * Math.max(0, remaining)));
				}
			}

			// 前方更低限速的预测制动包络（MTR 的 getUpcomingSlowerSpeed 同理，但用参考 B 档）
			if (deceleration > 0) {
				final double horizon = currentLimit * currentLimit / (2 * deceleration) + 10;
				for (int i = headIndex + 1; i >= 0 && i < path.size(); i++) {
					final PathData pathData = path.get(i);
					final double distance = pathData.getStartDistance() - railProgress;
					if (distance > horizon) {
						break;
					}
					final double pathLimit = pathData.getSpeedLimitMetersPerMillisecond();
					if (pathLimit < currentLimit) {
						limit = Math.min(limit, Math.sqrt(pathLimit * pathLimit + 2 * deceleration * Math.max(0, distance)));
					}
				}
			}

			limit = Math.min(limit, SpeedLogic.getTrainMaxSpeedMetersPerMillisecond(vehicle));
			return Math.max(0, limit);
		} catch (Throwable ignored) {
			return 0;
		}
	}

	private static int indexOf(ObjectImmutableList<PathData> path, double railProgress) {
		int low = 0;
		int high = path.size() - 1;
		int result = 0;
		while (low <= high) {
			final int mid = (low + high) >>> 1;
			if (path.get(mid).getStartDistance() <= railProgress) {
				result = mid;
				low = mid + 1;
			} else {
				high = mid - 1;
			}
		}
		return result;
	}

	// ------------------------------------------------------------------ YMTR 风格停车对标评分

	private static final ConcurrentHashMap<Long, ScoreState> SCORES = new ConcurrentHashMap<>();

	private static final class ScoreState {
		private double stoppingPoint = Double.NaN;
		private double peakSpeed;
		private long peakTimeMillis;
		private int minPower;
		private boolean moved;
		private boolean scored;
	}

	/** 每帧调用（HUD 渲染入口）：只跟踪「正在乘坐该车 + 当前是手动驾驶」的列车。 */
	public static void onFrame(VehicleExtension vehicle) {
		try {
			Config.load();
			if (vehicle == null) {
				return;
			}
			final long id = vehicle.getId();
			if (!Config.hudStoppingScore || !vehicle.vehicleExtraData.getIsCurrentlyManual()) {
				SCORES.remove(id);
				return;
			}
			final double speed = vehicle.getSpeed();
			final int power = vehicle.vehicleExtraData.getPowerLevel();
			final double stoppingPoint = vehicle.vehicleExtraData.getStoppingPoint();
			final ScoreState state = SCORES.computeIfAbsent(id, k -> new ScoreState());
			if (Double.isNaN(state.stoppingPoint) || Math.abs(state.stoppingPoint - stoppingPoint) > 0.01) {
				state.stoppingPoint = stoppingPoint;
				state.peakSpeed = 0;
				state.peakTimeMillis = 0;
				state.minPower = 0;
				state.moved = false;
				state.scored = false;
			}
			if (state.scored) {
				return;
			}
			if (speed > 0.000001) {
				state.moved = true;
				if (speed > state.peakSpeed) {
					state.peakSpeed = speed;
					state.peakTimeMillis = System.currentTimeMillis();
				}
				if (power < state.minPower) {
					state.minPower = power;
				}
			} else if (state.moved) {
				state.scored = true;
				score(vehicle, state, stoppingPoint);
			}
		} catch (Throwable ignored) {
		}
	}

	private static void score(VehicleExtension vehicle, ScoreState state, double stoppingPoint) {
		try {
			final double railProgress = ((VehicleSchemaAccess) (Object) vehicle).mtr4a$getRailProgress();
			final double absDeviation = Math.abs(stoppingPoint - railProgress);
			final long actualMillis = Math.max(0, System.currentTimeMillis() - state.peakTimeMillis);
			final double acceleration = Math.max(vehicle.vehicleExtraData.getAcceleration(), 0.0000001);
			final double refMillis = state.peakSpeed / acceleration * 1000.0;

			final double distanceScore = Math.max(0, 60.0 * Math.exp(-absDeviation / 2.0));
			final double timeScore = actualMillis <= refMillis * 1.5 ? 40.0 : Math.max(0, 40.0 * (refMillis * 1.5 / actualMillis));
			final int brakePenalty = state.minPower <= -8 ? 15 : state.minPower <= -7 ? 7 : state.minPower <= -6 ? 3 : 0;
			final double total = Math.max(0, distanceScore + timeScore - brakePenalty);

			final String color = total >= 90 ? "§a" : total >= 70 ? "§e" : "§c";
			final String message = "§6【停车对标】§r " + color + String.format("%.1f", total) + "§r/100"
					+ "  偏差 " + String.format("%.1f", absDeviation) + "m§7(" + String.format("%.1f", distanceScore) + "/60)"
					+ " §r 用时 " + String.format("%.2f", actualMillis / 1000.0) + "s§7(" + String.format("%.1f", timeScore) + "/40)"
					+ (brakePenalty > 0 ? " §c-" + brakePenalty + " B" + (-state.minPower) : "");
			final MinecraftClient client = MinecraftClient.getInstance();
			final ClientPlayerEntity player = client != null ? client.getPlayerMapped() : null;
			if (player != null) {
				player.sendMessage(Text.cast(TextHelper.literal(message)), false);
			}
		} catch (Throwable ignored) {
		}
	}
}
