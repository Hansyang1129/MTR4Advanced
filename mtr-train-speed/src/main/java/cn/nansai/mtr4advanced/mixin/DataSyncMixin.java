package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.RouteRailAttribution;
import cn.nansai.mtr4advanced.RouteRailSpeedRegistry;
import org.mtr.core.data.Data;
import org.mtr.core.data.Depot;
import org.mtr.core.simulation.Simulator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 服务器数据加载/更新完成后（Data.sync）重新收集各车厂的「交路 → 轨道」集合，
 * 这样不用先去刷新某个车厂，交路数据里就已经带着这份集合，客户端第一次打开「按交路限速」也能列出。
 */
@Mixin(Data.class)
public class DataSyncMixin {

	@Inject(method = "sync", at = @At("TAIL"))
	private void mtr4a$onSync(CallbackInfo callbackInfo) {
		if ((Object) this instanceof Simulator) {
			try {
				final Simulator simulator = (Simulator) (Object) this;
				RouteRailSpeedRegistry.activateOnStartup(simulator);
				// 先清空再对所有车厂做并集（避免「某个车厂清掉别的车厂分到的轨道」）
				RouteRailAttribution.clearAll(simulator);
				for (final Depot depot : simulator.depots) {
					RouteRailAttribution.computeForDepot(depot);
				}
				int routesWithRails = 0;
				for (final org.mtr.core.data.Route route : simulator.routes) {
					final String encoded = ((cn.nansai.mtr4advanced.api.RouteRailSpeedAccess) (Object) route).mtr4a$encodeRailIds();
					if (encoded != null && !encoded.isEmpty()) {
						routesWithRails++;
					}
				}
				System.out.println("[MTR4A] data-sync rail attribution: depots=" + simulator.depots.size() + " routesWithRails=" + routesWithRails + "/" + simulator.routes.size());
			} catch (Throwable ignored) {
			}
		}
	}
}
