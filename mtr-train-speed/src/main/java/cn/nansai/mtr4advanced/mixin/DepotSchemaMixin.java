package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.DepotLateSkipAccess;
import cn.nansai.mtr4advanced.api.DepotRepeatAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.generated.data.DepotSchema;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.serializer.WriterBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 把车厂的「晚点跳过车站」模式写进序列化数据。 */
@Mixin(DepotSchema.class)
public class DepotSchemaMixin {

	/**
	 * 解析放在 DepotSchema.updateData 上，而不是 Depot.updateData 上。
	 *
	 * <p>客户端收到车辆段更新时可能用 {@code new Depot(reader, data)} 重建对象，而
	 * {@code Depot(ReaderBase, Data)} 构造函数调用的是 {@code super.updateData(readerBase)}
	 * （直接走 DepotSchema），不会经过 Depot#updateData 的注入 —— 字段会永远读回 0，
	 * 界面显示「传统」，下次保存又把 0 写回服务器。</p>
	 */
	@Inject(method = "updateData", at = @At("TAIL"))
	private void mtr4a$updateData(ReaderBase readerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof Depot) {
			readerBase.unpackDouble("lateSkipStationMode", value -> ((DepotLateSkipAccess) (Object) this).mtr4a$setLateSkipStationMode((int) Math.round(value)));
			readerBase.unpackDouble("mtr4aRepeatMode", value -> ((DepotRepeatAccess) (Object) this).mtr4a$setRepeatMode((int) Math.round(value)));
			readerBase.unpackDouble("mtr4aRepeatCount", value -> ((DepotRepeatAccess) (Object) this).mtr4a$setRepeatCount((int) Math.round(value)));
			readerBase.unpackDouble("mtr4aRepeatEndMinute", value -> ((DepotRepeatAccess) (Object) this).mtr4a$setRepeatEndMinute((int) Math.round(value)));
			readerBase.unpackDouble("mtr4aRepeatAccumulateDelay", value -> ((DepotRepeatAccess) (Object) this).mtr4a$setRepeatAccumulateDelay(value != 0));
			readerBase.unpackDouble("mtr4aRepeatHeadwaySeconds", value -> ((DepotRepeatAccess) (Object) this).mtr4a$setRepeatHeadwaySeconds((int) Math.round(value)));
		}
	}

	@Inject(method = "serializeData", at = @At("TAIL"))
	private void mtr4a$serializeData(WriterBase writerBase, CallbackInfo callbackInfo) {
		if ((Object) this instanceof Depot) {
			writerBase.writeDouble("lateSkipStationMode", ((DepotLateSkipAccess) (Object) this).mtr4a$getLateSkipStationMode());
			final DepotRepeatAccess repeat = (DepotRepeatAccess) (Object) this;
			writerBase.writeDouble("mtr4aRepeatMode", repeat.mtr4a$getRepeatMode());
			writerBase.writeDouble("mtr4aRepeatCount", repeat.mtr4a$getRepeatCount());
			writerBase.writeDouble("mtr4aRepeatEndMinute", repeat.mtr4a$getRepeatEndMinute());
			writerBase.writeDouble("mtr4aRepeatAccumulateDelay", repeat.mtr4a$isRepeatAccumulateDelay() ? 1 : 0);
			writerBase.writeDouble("mtr4aRepeatHeadwaySeconds", repeat.mtr4a$getRepeatHeadwaySeconds());
		}
	}
}
