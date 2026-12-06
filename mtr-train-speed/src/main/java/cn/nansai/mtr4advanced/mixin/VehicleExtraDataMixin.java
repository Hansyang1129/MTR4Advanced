package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.VehicleSkipAnnounceAccess;
import org.mtr.core.data.VehicleExtraData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 记录「因晚点跳过」的站台范围，客户端用来补一条不停靠播报。 */
@Mixin(VehicleExtraData.class)
public class VehicleExtraDataMixin implements VehicleSkipAnnounceAccess {

	@Unique
	private double mtr4a$skipUntil;

	@Override
	public double mtr4a$getSkipUntil() {
		return mtr4a$skipUntil;
	}

	@Override
	public void mtr4a$setSkipUntil(double skipUntil) {
		mtr4a$skipUntil = skipUntil;
	}
}
