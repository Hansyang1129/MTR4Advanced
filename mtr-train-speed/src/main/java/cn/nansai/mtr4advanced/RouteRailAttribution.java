package cn.nansai.mtr4advanced;

import cn.nansai.mtr4advanced.api.RouteRailSpeedAccess;
import cn.nansai.mtr4advanced.mixin.access.VehiclePlatformRouteInfoAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Route;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectList;

/**
 * 给每条交路收集「经过的轨道」，供「按交路限速」界面过滤。
 *
 * <p>不再自己发明站台队列：车厂主路径（{@code Depot.getPath}）里每个 PathData 都带 {@code stopIndex}
 * （它属于 platformsInRoute 的哪一段），直接用 MTR 自己的 {@code getVehiclePlatformRouteInfo(stopIndex)}
 * 拿到「即将到达站台所属交路」（首站为 null 时退到 nextRoute，和车头显示一致）。</p>
 *
 * <p>服务器启动 / 数据同步时：先 {@link #clearAll(Simulator)} 再对所有车厂取并集。</p>
 */
public final class RouteRailAttribution {

	private RouteRailAttribution() {
	}

	public static synchronized void clearAll(Simulator simulator) {
		if (simulator == null) {
			return;
		}
		try {
			for (final Route route : simulator.routes) {
				((RouteRailSpeedAccess) (Object) route).mtr4a$clearRailHexIds();
			}
		} catch (Throwable ignored) {
		}
	}

	public static synchronized void computeForDepot(Depot depot) {
		if (depot == null) {
			return;
		}
		try {
			final ObjectList<PathData> path = depot.getPath();
			if (path == null || path.isEmpty()) {
				return;
			}
			for (int i = 0; i < path.size(); i++) {
				final PathData pathData = path.get(i);
				final int stopIndex = pathData.getStopIndex();
				if (stopIndex < 0) {
					continue;
				}
				Route route = null;
				try {
					final VehicleExtraData.VehiclePlatformRouteInfo info = depot.getVehiclePlatformRouteInfo(stopIndex);
					if (info != null) {
						final VehiclePlatformRouteInfoAccess access = (VehiclePlatformRouteInfoAccess) (Object) info;
						route = access.mtr4a$getThisRoute();
						if (route == null) {
							route = access.mtr4a$getNextRoute();
						}
						if (route == null) {
							route = access.mtr4a$getPreviousRoute();
						}
					}
				} catch (Throwable ignored) {
				}
				if (route != null) {
					final String hex = RouteRailSpeedRegistry.railHexId(pathData);
					if (!hex.isEmpty()) {
						((RouteRailSpeedAccess) (Object) route).mtr4a$addRailHexId(hex);
					}
				}
			}
		} catch (Throwable ignored) {
		}
	}
}
