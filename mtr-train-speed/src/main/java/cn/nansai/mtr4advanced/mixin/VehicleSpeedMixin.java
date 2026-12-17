package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.RouteRailSpeedRegistry;
import cn.nansai.mtr4advanced.SpeedLogic;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 覆盖 Vehicle#simulateMoving 里的两个取值：
 *
 * 1. pathData.getSpeedLimitMetersPerMillisecond()
 *    —— 先按「交路 × 轨道」覆盖值替换（没有则用轨道自身），再走车尾控制提速 / 侧线上限。
 *
 * 2. Siding#getUpcomingSlowerSpeed(...)
 *    —— 前瞻制动曲线：同样按「交路 × 轨道」覆盖值重新算（SpeedLogic.upcomingSlowerSpeed），再套硬上限。
 */
@Mixin(Vehicle.class)
public class VehicleSpeedMixin {

    @Redirect(
            method = "simulateMoving",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getSpeedLimitMetersPerMillisecond()D")
    )
    private double mtr4a$railSpeedLimit(PathData pathData) {
        final Vehicle vehicle = (Vehicle) (Object) this;
        final long routeId = SpeedLogic.getCurrentRouteId(vehicle);
        final double rawLimit = SpeedLogic.vehicleRailLimit(vehicle, pathData, true);
        return SpeedLogic.getAccelerationTarget(vehicle, rawLimit);
    }

    @Redirect(
            method = "simulateMoving",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/mtr/core/data/Siding;getUpcomingSlowerSpeed(Lorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectList;IDDD)D"
            )
    )
    private double mtr4a$upcomingSlowerSpeed(
            ObjectList<PathData> path, int currentIndex, double railProgress, double currentSpeed, double deceleration
    ) {
        final Vehicle vehicle = (Vehicle) (Object) this;
        final long routeId = SpeedLogic.getCurrentRouteId(vehicle);
        final double original = SpeedLogic.upcomingSlowerSpeed(path, currentIndex, railProgress, currentSpeed, deceleration, routeId, true);
        return SpeedLogic.getDecelerationTarget(vehicle, original);
    }
}
