package cn.nansai.mtr4advanced.api;

/** 车辆同步字段：这一站因晚点被跳过时，直到哪个 railProgress 为止需要播报「不停靠」。 */
public interface VehicleSkipAnnounceAccess {

	/** 被跳过站台的 endDistance；0 = 当前没有跳过 */
	double mtr4a$getSkipUntil();

	void mtr4a$setSkipUntil(double skipUntil);
}
