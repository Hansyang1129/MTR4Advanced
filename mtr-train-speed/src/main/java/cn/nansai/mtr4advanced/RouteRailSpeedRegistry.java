package cn.nansai.mtr4advanced;

import cn.nansai.mtr4advanced.api.RouteRailSpeedAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Route;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/**
 * 「交路 × 轨道限速」运行时查表 + 有效限速取值（服务端权威）。
 *
 * <p>两份数据：</p>
 * <ul>
 *   <li><b>configured</b>：用户设置的值（保存在 Route.mtr4aRailSpeeds，随交路同步/存档）</li>
 *   <li><b>active</b>：当前运行生效的值。只有「刷新路线」（generatePathDistancesAndTimeSegments）才把 configured
 *       快照进 active —— 实现「刷新的时候再变」；服务器启动时激活一次，让存档里的设置生效。</li>
 * </ul>
 *
 * <p>时刻表推算用 configured（刷新时正好用新值），车辆运行时（目标速度 / 占用最低限速 / 前瞻）用 active。</p>
 */
public final class RouteRailSpeedRegistry {

	private static final Long2ObjectOpenHashMap<RouteRailSpeedAccess> MAP = new Long2ObjectOpenHashMap<>();
	/** routeId → (railHexId → km/h)，生效中的快照 */
	private static final Long2ObjectOpenHashMap<HashMap<String, Integer>> ACTIVE = new Long2ObjectOpenHashMap<>();
	/** 已做过启动激活的 Simulator（按实例区分，避免新存档/新服不激活） */
	private static final Set<Simulator> STARTUP_ACTIVATED = new HashSet<>();

	private RouteRailSpeedRegistry() {
	}

	public static synchronized void register(Route route) {
		if (route != null) {
			MAP.put(route.getId(), (RouteRailSpeedAccess) (Object) route);
		}
	}

	public static synchronized RouteRailSpeedAccess get(long routeId) {
		return MAP.get(routeId);
	}

	public static String railHexId(PathData pathData) {
		try {
			final Rail rail = pathData.getRail();
			return rail == null ? "" : rail.getHexId();
		} catch (Throwable ignored) {
			return "";
		}
	}

	// ------------------------------------------------------------------ active 快照

	/** 服务器启动首次 sync：把所有交路的 configured 快照进 active（让存档里的设置生效） */
	public static synchronized void activateOnStartup(Simulator simulator) {
		if (simulator == null || !STARTUP_ACTIVATED.add(simulator)) {
			return;
		}
		try {
			for (final Route route : simulator.routes) {
				copyRouteToActive(route);
			}
		} catch (Throwable ignored) {
		}
	}

	/** 刷新路线：该车厂涉及的每条交路把 configured 快照进 active（连同时刻表一起生效） */
	public static synchronized void activateDepot(Depot depot) {
		if (depot == null) {
			return;
		}
		try {
			int routes = 0;
			int entries = 0;
			for (final Route route : depot.routes) {
				copyRouteToActive(route);
				routes++;
				final HashMap<String, Integer> snapshot = ACTIVE.get(route.getId());
				if (snapshot != null) {
					entries += snapshot.size();
				}
			}
			System.out.println("[MTR4A] active snapshot: depot=" + depot.getName() + " routes=" + routes + " entries=" + entries);
		} catch (Throwable ignored) {
		}
	}

	private static void copyRouteToActive(Route route) {
		if (route == null) {
			return;
		}
		final RouteRailSpeedAccess access = (RouteRailSpeedAccess) (Object) route;
		final HashMap<String, Integer> snapshot = new HashMap<>();
		final String encoded = access == null ? "" : access.mtr4a$encodeRailSpeeds();
		if (encoded != null && !encoded.isEmpty()) {
			for (final String part : encoded.split(";")) {
				final int eq = part.indexOf('=');
				if (eq > 0) {
					try {
						final int value = Integer.parseInt(part.substring(eq + 1));
						if (value >= 0) {
							snapshot.put(part.substring(0, eq), value);
						}
					} catch (NumberFormatException ignored) {
					}
				}
			}
		}
		ACTIVE.put(route.getId(), snapshot);
	}

	/** 该交路在这根轨道上是否有生效中的覆盖（诊断日志用） */
	public static boolean hasActiveOverride(long routeId, PathData pathData) {
		final HashMap<String, Integer> snapshot = ACTIVE.get(routeId);
		if (snapshot == null) {
			return false;
		}
		final Integer value = snapshot.get(railHexId(pathData));
		return value != null && value > 0;
	}

	// ------------------------------------------------------------------ 取值

	/** 配置值（时刻表推算 / UI 用）：交路对这根轨道设了值就用它，否则轨道自身限速 */
	public static double effectiveSpeedLimitMetersPerMillisecond(long routeId, PathData pathData) {
		return speedLimitMetersPerMillisecond(routeId, pathData, false);
	}

	/**
	 * @param active true = 取生效中的快照（车辆运行时）；false = 取配置值（时刻表推算）
	 */
	public static double speedLimitMetersPerMillisecond(long routeId, PathData pathData, boolean active) {
		try {
			final String hex = railHexId(pathData);
			if (!hex.isEmpty()) {
				if (active) {
					final HashMap<String, Integer> snapshot = ACTIVE.get(routeId);
					final Integer value = snapshot == null ? null : snapshot.get(hex);
					if (value != null && value > 0) {
						return SpeedLogic.kilometersPerHourToMetersPerMillisecond(value);
					}
				} else {
					final RouteRailSpeedAccess access = get(routeId);
					if (access != null) {
						final int kilometersPerHour = access.mtr4a$getRailSpeedKmh(hex);
						if (kilometersPerHour > 0) {
							return SpeedLogic.kilometersPerHourToMetersPerMillisecond(kilometersPerHour);
						}
					}
				}
			}
		} catch (Throwable ignored) {
		}
		return pathData.getSpeedLimitMetersPerMillisecond();
	}
}
