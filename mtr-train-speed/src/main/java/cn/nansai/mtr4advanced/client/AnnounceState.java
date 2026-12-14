package cn.nansai.mtr4advanced.client;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端播报状态（按车辆 id 记录）。
 *
 * <p>不能放在 VehicleExtension 的实例字段里：MTR 客户端收到 VehicleUpdate 时会把
 * VehicleExtension 整个删掉重建（PacketUpdateVehiclesLifts.updateVehiclesOrLifts），
 * 实例字段每次更新都会清零 → 同一个站会被反复播报（刷屏）。</p>
 *
 * <p>对同一辆车、同一次跳过（同一个 skipUntil），「不停靠」播报最多 3 次。</p>
 */
public final class AnnounceState {

	/** 同一次跳过最多播报几次 */
	public static final int MAX_ANNOUNCE_PER_SKIP = 3;

	private static final ConcurrentHashMap<Long, Record> RECORDS = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<Long, Double> PATCHED = new ConcurrentHashMap<>();

	private AnnounceState() {
	}

	/** 这次调用是否允许播报（同一辆车、同一个 skipUntil 累计最多 3 次） */
	public static boolean tryAnnounce(long vehicleId, double skipUntil) {
		final boolean[] allowed = {false};
		RECORDS.compute(vehicleId, (id, record) -> {
			if (record == null || record.skipUntil != skipUntil) {
				record = new Record(skipUntil);
			}
			if (record.count < MAX_ANNOUNCE_PER_SKIP) {
				record.count++;
				allowed[0] = true;
			}
			return record;
		});
		return allowed[0];
	}

	/** 是否已经补过下一站播报触发点 */
	public static boolean markPatched(long vehicleId, double skipUntil) {
		final Double previous = PATCHED.put(vehicleId, skipUntil);
		return previous == null || previous != skipUntil;
	}

	/** 这一趟跳过结束（驶过 / skipUntil 清空）时重置，避免同站下一圈不再播报 */
	public static void reset(long vehicleId) {
		RECORDS.remove(vehicleId);
		PATCHED.remove(vehicleId);
	}

	private static final class Record {
		private final double skipUntil;
		private int count;

		private Record(double skipUntil) {
			this.skipUntil = skipUntil;
		}
	}
}
