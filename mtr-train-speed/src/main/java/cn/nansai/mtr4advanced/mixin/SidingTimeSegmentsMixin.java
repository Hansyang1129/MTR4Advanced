package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.Config;
import cn.nansai.mtr4advanced.RouteRailAttribution;
import cn.nansai.mtr4advanced.RouteRailSpeedRegistry;
import cn.nansai.mtr4advanced.SpeedLogic;
import cn.nansai.mtr4advanced.api.RouteRailSpeedAccess;
import cn.nansai.mtr4advanced.api.SidingMaxSpeedAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.data.Siding;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 让侧线的时刻表推算（Siding#generatePathDistancesAndTimeSegments）也走现实逻辑：
 *
 * 1. 套用「列车最高时速」；
 * 2. 按【这条侧线自己的列车长度】做「车尾控制提速」；
 * 3. 新：按【当前路段对应的交路】套用「交路 × 轨道限速」覆盖（并顺便收集每条交路经过的轨道，供界面过滤）。
 *
 * <p>路线归属：复刻 MTR 自己的 routePlatformInfoList 游标 —— MTR 按 area.routes 顺序把各交路站台排成队列，
 * 每驶过一个站台（pathData.savedRailBaseId != 0）消费队首同站台项；当前路段的「有效交路」= 队首站的交路。
 * 与 MTR 记录 route.durations 的口径一致。</p>
 */
@Mixin(Siding.class)
public class SidingTimeSegmentsMixin {

    /** 本次循环捕获的完整路径（从 getUpcomingSlowerSpeed 的入参拿到，局部变量拿不到） */
    @Unique
    private ObjectList<PathData> mtr4a$capturedPath;

    /** 本次循环的车头里程（局部变量，只能从 getUpcomingSlowerSpeed 的入参拿到） */
    @Unique
    private double mtr4a$capturedRailProgress = Double.NaN;

    /** 这条侧线的列车总长（米），每次重算路径时刷新 */
    @Unique
    private double mtr4a$capturedVehicleLength = -1;

    // ---- 路线归属（复刻 MTR 的 routePlatformInfoList） ----
    @Unique
    private ObjectArrayList<Route> mtr4a$tsRoutes;

    @Unique
    private LongArrayList mtr4a$tsPlatforms;

    @Unique
    private int mtr4a$tsCurrentIndex = -1;

    @Unique
    private int mtr4a$tsLastConsumed = -1;

    @Unique
    private PathData mtr4a$tsCurrentPathData;

    @Unique
    private Route mtr4a$tsActiveRoute;

    /** 推算完成后：按车厂主路径重新收集各交路的「经过轨道」集合（供界面过滤） */
    @Inject(method = "generatePathDistancesAndTimeSegments", at = @At("TAIL"))
    private void mtr4a$tsFinish(CallbackInfo callbackInfo) {
        try {
            final Depot depot = ((Siding) (Object) this).area;
            // 刷新路线：配置值此刻正式生效（运行时与时刻表同步切换）；轨道集合由 Data.sync 统一重算
            RouteRailSpeedRegistry.activateDepot(depot);
            System.out.println("[MTR4A] route refresh activate: depot=" + (depot == null ? "null" : depot.getName()) + " routes=" + (depot == null ? 0 : depot.routes.size()));
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "generatePathDistancesAndTimeSegments", at = @At("HEAD"))
    private void mtr4a$tsInit(CallbackInfo callbackInfo) {
        mtr4a$capturedPath = null;
        mtr4a$capturedRailProgress = Double.NaN;
        mtr4a$capturedVehicleLength = -1;
        mtr4a$tsRoutes = null;
        mtr4a$tsPlatforms = null;
        mtr4a$tsCurrentIndex = -1;
        mtr4a$tsLastConsumed = -1;
        mtr4a$tsCurrentPathData = null;
        mtr4a$tsActiveRoute = null;
        try {
            final Depot depot = ((Siding) (Object) this).area;
            if (depot == null) {
                return;
            }
            final ObjectArrayList<Route> routes = new ObjectArrayList<>();
            final LongArrayList platforms = new LongArrayList();
            for (final Route route : depot.routes) {
                final ObjectArrayList<RoutePlatformData> routePlatforms = route.getRoutePlatforms();
                for (int j = 0; j < routePlatforms.size(); j++) {
                    final RoutePlatformData routePlatformData = routePlatforms.get(j);
                    final long platformId = routePlatformData.platform == null ? 0 : routePlatformData.platform.getId();
                    if (j == 0 && !platforms.isEmpty() && platforms.getLong(platforms.size() - 1) == platformId) {
                        platforms.removeLong(platforms.size() - 1);
                        routes.remove(routes.size() - 1);
                    }
                    routes.add(route);
                    platforms.add(platformId);
                }
            }
            mtr4a$tsRoutes = routes;
            mtr4a$tsPlatforms = platforms;
        } catch (Throwable ignored) {
        }
    }

    /** 与 MTR 的 routePlatformInfoList 消费逻辑一致：处理完 index 之前的路径项后，消费对应站台的队首项 */
    @Unique
    private void mtr4a$tsEnsureIndex(ObjectList<PathData> path, int targetIndex) {
        if (path == null || targetIndex < 0 || targetIndex >= path.size()) {
            return;
        }
        if (targetIndex == mtr4a$tsCurrentIndex) {
            return;
        }
        try {
            if (mtr4a$tsRoutes != null && mtr4a$tsPlatforms != null) {
                for (int j = Math.max(0, mtr4a$tsLastConsumed + 1); j < targetIndex; j++) {
                    final long platformId = path.get(j).getSavedRailBaseId();
                    if (platformId != 0) {
                        while (!mtr4a$tsPlatforms.isEmpty() && mtr4a$tsPlatforms.getLong(0) == platformId) {
                            mtr4a$tsPlatforms.removeLong(0);
                            mtr4a$tsRoutes.remove(0);
                        }
                    }
                }
            }
            mtr4a$tsLastConsumed = targetIndex - 1;
            mtr4a$tsCurrentIndex = targetIndex;
            mtr4a$tsCurrentPathData = path.get(targetIndex);
            mtr4a$tsActiveRoute = mtr4a$tsRoutes == null || mtr4a$tsRoutes.isEmpty() ? null : mtr4a$tsRoutes.get(0);
        } catch (Throwable ignored) {
        }
    }

    @Unique
    private void mtr4a$tsEnsureForPathData(ObjectList<PathData> path, PathData pathData) {
        if (path == null || pathData == null) {
            return;
        }
        if (pathData == mtr4a$tsCurrentPathData && mtr4a$tsCurrentIndex >= 0) {
            return;
        }
        for (int i = Math.max(0, mtr4a$tsCurrentIndex + 1); i < path.size(); i++) {
            if (path.get(i) == pathData) {
                mtr4a$tsEnsureIndex(path, i);
                return;
            }
        }
    }

    @Unique
    private long mtr4a$tsActiveRouteId() {
        return mtr4a$tsActiveRoute == null ? 0 : mtr4a$tsActiveRoute.getId();
    }

    @Unique
    private double mtr4a$maxSpeedMetersPerMillisecond() {
        Config.load();
        if (!Config.applyMaxSpeedToTimeSegments) {
            return Double.MAX_VALUE;
        }
        double kilometersPerHour = ((SidingMaxSpeedAccess) this).mtr4a$getTrainMaxSpeedKilometersPerHour();
        if (kilometersPerHour <= 0) {
            kilometersPerHour = Config.defaultMaxSpeedKilometersPerHour;
        }
        return kilometersPerHour > 0 ? SpeedLogic.kilometersPerHourToMetersPerMillisecond(kilometersPerHour) : Double.MAX_VALUE;
    }

    /**
     * 先于 getSpeedLimitMetersPerMillisecond 执行（同一轮循环里 777 -> 819），
     * 借这次调用把 path / railProgress 抓下来，并做「按交路」的前方更慢限速前瞻。
     */
    @Redirect(
            method = "generatePathDistancesAndTimeSegments",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/mtr/core/data/Siding;getUpcomingSlowerSpeed(Lorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectList;IDDD)D"
            )
    )
    private double mtr4a$captureAndCapUpcomingSlowerSpeed(
            ObjectList<PathData> path, int currentIndex, double railProgress, double currentSpeed, double deceleration
    ) {
        mtr4a$capturedPath = path;
        mtr4a$capturedRailProgress = railProgress;
        mtr4a$capturedVehicleLength = Siding.getTotalVehicleLength(((Siding) (Object) this).getVehicleCars());
        mtr4a$tsEnsureIndex(path, currentIndex);
        final double original = SpeedLogic.upcomingSlowerSpeed(path, currentIndex, railProgress, currentSpeed, deceleration, mtr4a$tsActiveRouteId());
        return original < 0 ? original : Math.min(original, mtr4a$maxSpeedMetersPerMillisecond());
    }

    /**
     * 轨段限速：先按「交路×轨道」覆盖值（没有则轨道自身）取基础限速，
     * 再按「整列车占用区间内的最低限速」压一遍（车尾控制提速），最后套列车最高时速。
     */
    @Redirect(
            method = "generatePathDistancesAndTimeSegments",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getSpeedLimitMetersPerMillisecond()D")
    )
    private double mtr4a$capRailSpeedLimit(PathData pathData) {
        Config.load();
        final ObjectList<PathData> path = mtr4a$capturedPath;
        mtr4a$tsEnsureForPathData(path, pathData);
        final long routeId = mtr4a$tsActiveRouteId();
        double limit = path != null && mtr4a$tsCurrentIndex >= 0 && mtr4a$tsCurrentIndex < path.size() && path.get(mtr4a$tsCurrentIndex) == pathData
                ? SpeedLogic.speedLimitForPath(path, mtr4a$tsCurrentIndex, routeId, false)
                : RouteRailSpeedRegistry.effectiveSpeedLimitMetersPerMillisecond(routeId, pathData);

        if (Config.applyVehicleLengthToTimeSegments && path != null && !Double.isNaN(mtr4a$capturedRailProgress)) {
            final double vehicleLength = mtr4a$capturedVehicleLength;
            if (vehicleLength > 0) {
                final double head = mtr4a$capturedRailProgress;
                limit = Math.min(limit, SpeedLogic.occupiedMinimumSpeedLimit(path, head - vehicleLength, head, limit, routeId));
            }
        }

        return Math.min(limit, mtr4a$maxSpeedMetersPerMillisecond());
    }
}
