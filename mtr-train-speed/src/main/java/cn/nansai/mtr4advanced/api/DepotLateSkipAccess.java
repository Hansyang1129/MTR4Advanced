package cn.nansai.mtr4advanced.api;

/** 车厂（Depot）上的「晚点跳过车站」三态设置。 */
public interface DepotLateSkipAccess {

	/** 0 = 传统（不跳过）、1 = 停站时决定、2 = 实时 */
	int mtr4a$getLateSkipStationMode();

	void mtr4a$setLateSkipStationMode(int mode);
}
