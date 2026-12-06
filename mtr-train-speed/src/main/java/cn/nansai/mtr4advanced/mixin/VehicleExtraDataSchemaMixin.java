package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.VehicleSkipAnnounceAccess;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.generated.data.VehicleExtraDataSchema;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.serializer.WriterBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 把「跳过到哪个 railProgress」同步给客户端（车辆数据随 VehicleUpdate 下发）。 */
@Mixin(VehicleExtraDataSchema.class)
public class VehicleExtraDataSchemaMixin {

	@Inject(method = "serializeData", at = @At("TAIL"))
	private void mtr4a$serializeData(WriterBase writerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof VehicleExtraData) {
			writerBase.writeDouble("mtr4aSkipUntil", ((VehicleSkipAnnounceAccess) (Object) this).mtr4a$getSkipUntil());
		}
	}

	@Inject(method = "updateData", at = @At("TAIL"))
	private void mtr4a$updateData(ReaderBase readerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof VehicleExtraData) {
			readerBase.unpackDouble("mtr4aSkipUntil", value -> ((VehicleSkipAnnounceAccess) (Object) this).mtr4a$setSkipUntil(value));
		}
	}
}
