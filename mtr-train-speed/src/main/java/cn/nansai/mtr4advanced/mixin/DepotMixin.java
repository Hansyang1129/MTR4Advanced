package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.DepotLateSkipAccess;
import cn.nansai.mtr4advanced.api.DepotRepeatAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.serializer.ReaderBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 给车厂加「晚点跳过车站」三态设置（0 传统 / 1 停站时 / 2 实时）。 */
@Mixin(Depot.class)
public class DepotMixin implements DepotLateSkipAccess, DepotRepeatAccess {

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

	@Unique
	private int mtr4a$repeatMode;
	@Unique
	private int mtr4a$repeatCount = 1;
	@Unique
	private int mtr4a$repeatEndMinute = -1;
	@Unique
	private boolean mtr4a$repeatAccumulateDelay = true;
	@Unique
	private int mtr4a$repeatHeadwaySeconds;

	@Override
	public int mtr4a$getRepeatMode() {
		return Math.max(0, Math.min(2, mtr4a$repeatMode));
	}

	@Override
	public void mtr4a$setRepeatMode(int mode) {
		mtr4a$repeatMode = Math.max(0, Math.min(2, mode));
	}

	@Override
	public int mtr4a$getRepeatCount() {
		return Math.max(1, mtr4a$repeatCount);
	}

	@Override
	public void mtr4a$setRepeatCount(int count) {
		mtr4a$repeatCount = Math.max(1, Math.min(9999, count));
	}

	@Override
	public int mtr4a$getRepeatEndMinute() {
		return mtr4a$repeatEndMinute < 0 || mtr4a$repeatEndMinute >= 24 * 60 ? -1 : mtr4a$repeatEndMinute;
	}

	@Override
	public void mtr4a$setRepeatEndMinute(int minute) {
		mtr4a$repeatEndMinute = minute < 0 || minute >= 24 * 60 ? -1 : minute;
	}

	@Override
	public boolean mtr4a$isRepeatAccumulateDelay() {
		return mtr4a$repeatAccumulateDelay;
	}

	@Override
	public void mtr4a$setRepeatAccumulateDelay(boolean value) {
		mtr4a$repeatAccumulateDelay = value;
	}

	@Override
	public int mtr4a$getRepeatHeadwaySeconds() {
		return Math.max(0, mtr4a$repeatHeadwaySeconds);
	}

	@Override
	public void mtr4a$setRepeatHeadwaySeconds(int seconds) {
		mtr4a$repeatHeadwaySeconds = Math.max(0, Math.min(3600, seconds));
	}
}
