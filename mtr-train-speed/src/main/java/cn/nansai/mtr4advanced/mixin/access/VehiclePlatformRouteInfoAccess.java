package cn.nansai.mtr4advanced.mixin.access;

import org.mtr.core.data.Route;
import org.mtr.core.data.VehicleExtraData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** MTR 的 previous/this/next 路由字段是错位存放的：thisRoute=即将到达站台所属交路，nextRoute=再下一站所属交路。 */
@Mixin(VehicleExtraData.VehiclePlatformRouteInfo.class)
public interface VehiclePlatformRouteInfoAccess {

	@Accessor("previousRoute")
	Route mtr4a$getPreviousRoute();

	@Accessor("thisRoute")
	Route mtr4a$getThisRoute();

	@Accessor("nextRoute")
	Route mtr4a$getNextRoute();
}
