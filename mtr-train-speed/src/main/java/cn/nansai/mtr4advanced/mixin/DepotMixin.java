package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.DepotLateSkipAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.serializer.ReaderBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 给车厂加「晚点跳过车站」三态设置（0 传统 / 1 停站时 / 2 实时）。 */
@Mixin(Depot.class)
public class DepotMixin implements DepotLateSkipAccess {

	@Unique
	private int mtr4a$lateSkipStationMode;

	@Override
	public int mtr4a$getLateSkipStationMode() {
		return Math.max(0, Math.min(2, mtr4a$lateSkipStationMode));
	}

	@Override
	public void mtr4a$setLateSkipStationMode(int mode) {
		mtr4a$lateSkipStationMode = Math.max(0, Math.min(2, mode));
	}

	@Inject(method = "updateData", at = @At("TAIL"))
	private void mtr4a$updateData(ReaderBase readerBase, CallbackInfo callbackInfo) {
		readerBase.unpackDouble("lateSkipStationMode", value -> mtr4a$lateSkipStationMode = (int) Math.round(value));
	}
}
