package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.RoutePlatformRegistry;
import cn.nansai.mtr4advanced.RouteRailSpeedRegistry;
import cn.nansai.mtr4advanced.api.RouteRailSpeedAccess;
import org.mtr.core.data.Route;
import org.mtr.core.generated.data.RouteSchema;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.serializer.WriterBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 交路数据（加载或收到更新包）解析完成后：登记站台设置 + 解析「交路×轨道限速」并登记。 */
@Mixin(RouteSchema.class)
public class RouteSchemaMixin {

	@Inject(method = "serializeData", at = @At("TAIL"))
	private void mtr4a$serializeData(WriterBase writerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof Route) {
			try {
				final RouteRailSpeedAccess access = (RouteRailSpeedAccess) (Object) this;
				writerBase.writeString("mtr4aRailSpeeds", access.mtr4a$encodeRailSpeeds());
				writerBase.writeString("mtr4aRailIds", access.mtr4a$encodeRailIds());
			} catch (Throwable ignored) {
			}
		}
	}

	@Inject(method = "updateData", at = @At("HEAD"))
	private void mtr4a$beforeUpdateData(ReaderBase readerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof Route) {
			try {
				((RouteRailSpeedAccess) (Object) this).mtr4a$snapshotBeforeUpdate();
			} catch (Throwable ignored) {
			}
		}
	}

	@Inject(method = "updateData", at = @At("TAIL"))
	private void mtr4a$updateData(ReaderBase readerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof Route) {
			final Route route = (Route) (Object) this;
			try {
				final RouteRailSpeedAccess access = (RouteRailSpeedAccess) (Object) this;
				// 先用快照挡住「空站点/空名字」的不完整更新，再解析自定义字段
				access.mtr4a$restoreIfIncomplete();
				// 用 getString(默认空串)：缺失该键（旧数据 / 没装本模组的服务端）时按默认处理
				access.mtr4a$decodeRailSpeeds(readerBase.getString("mtr4aRailSpeeds", ""));
				access.mtr4a$decodeRailIds(readerBase.getString("mtr4aRailIds", ""));
			} catch (Throwable ignored) {
			}
			try {
				RoutePlatformRegistry.register(route);
				RouteRailSpeedRegistry.register(route);
			} catch (Throwable ignored) {
			}
		}
	}
}
