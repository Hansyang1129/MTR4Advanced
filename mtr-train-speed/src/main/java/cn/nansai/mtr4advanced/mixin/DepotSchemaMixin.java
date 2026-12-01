package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.DepotLateSkipAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.generated.data.DepotSchema;
import org.mtr.core.serializer.WriterBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 把车厂的「晚点跳过车站」模式写进序列化数据。 */
@Mixin(DepotSchema.class)
public class DepotSchemaMixin {

	@Inject(method = "serializeData", at = @At("TAIL"))
	private void mtr4a$serializeData(WriterBase writerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof Depot) {
			writerBase.writeDouble("lateSkipStationMode", ((DepotLateSkipAccess) (Object) this).mtr4a$getLateSkipStationMode());
		}
	}
}
