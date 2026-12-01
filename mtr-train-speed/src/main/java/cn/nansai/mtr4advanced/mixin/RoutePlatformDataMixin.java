package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.RoutePlatformDoorAccess;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.serializer.ReaderBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 给「交路 × 站台」加三个开关门字段 + 停站时间（秒；停站 -1 = 默认）。 */
@Mixin(RoutePlatformData.class)
public class RoutePlatformDataMixin implements RoutePlatformDoorAccess {

	@Unique
	private int mtr4a$doorDelaySeconds;

	@Unique
	private int mtr4a$doorCloseEarlySeconds;

	@Unique
	private boolean mtr4a$technicalStop;

	@Unique
	private int mtr4a$dwellTimeSeconds = -1;

	@Unique
	private int mtr4a$skipLateThresholdSeconds = -1;

	@Inject(method = "<init>(J)V", at = @At("TAIL"))
	private void mtr4a$initDefaultDwell(long platformId, CallbackInfo callbackInfo) {
		mtr4a$dwellTimeSeconds = -1;
	}

	@Inject(method = "<init>(Lorg/mtr/core/serializer/ReaderBase;)V", at = @At("TAIL"))
	private void mtr4a$initDefaultDwellFromReader(ReaderBase readerBase, CallbackInfo callbackInfo) {
		// 反序列化时没读到这个键就保持 -1（= 默认）
		if (mtr4a$dwellTimeSeconds < -1) {
			mtr4a$dwellTimeSeconds = -1;
		}
	}

	@Override
	public int mtr4a$getDoorDelaySeconds() {
		return mtr4a$doorDelaySeconds;
	}

	@Override
	public void mtr4a$setDoorDelaySeconds(int seconds) {
		mtr4a$doorDelaySeconds = Math.max(0, Math.min(3600, seconds));
	}

	@Override
	public int mtr4a$getDoorCloseEarlySeconds() {
		return mtr4a$doorCloseEarlySeconds;
	}

	@Override
	public void mtr4a$setDoorCloseEarlySeconds(int seconds) {
		mtr4a$doorCloseEarlySeconds = Math.max(0, Math.min(3600, seconds));
	}

	@Override
	public boolean mtr4a$isTechnicalStop() {
		return mtr4a$technicalStop;
	}

	@Override
	public void mtr4a$setTechnicalStop(boolean value) {
		mtr4a$technicalStop = value;
	}

	@Override
	public int mtr4a$getDwellTimeSeconds() {
		return mtr4a$dwellTimeSeconds;
	}

	@Override
	public void mtr4a$setDwellTimeSeconds(int seconds) {
		mtr4a$dwellTimeSeconds = Math.max(-1, Math.min(3600, seconds));
	}

	@Override
	public int mtr4a$getSkipLateThresholdSeconds() {
		return mtr4a$skipLateThresholdSeconds;
	}

	@Override
	public void mtr4a$setSkipLateThresholdSeconds(int seconds) {
		mtr4a$skipLateThresholdSeconds = Math.max(-1, Math.min(3600, seconds));
	}
}
