package cn.nansai.mtr4advanced.api;

/** 交路 × 轨道 的限速覆盖 + 该交路经过的轨道集合（用于「按交路限速」界面）。 */
public interface RouteRailSpeedAccess {

	/** 该交路在这根轨道上的限速（km/h）；-1 = 未设置，使用轨道自身限速 */
	int mtr4a$getRailSpeedKmh(String railHexId);

	void mtr4a$setRailSpeedKmh(String railHexId, int kilometersPerHour);

	String mtr4a$encodeRailSpeeds();

	void mtr4a$decodeRailSpeeds(String encoded);

	/** 该交路经过的轨道（刷新路线时由时刻表推算收集；仅用于界面过滤） */
	void mtr4a$addRailHexId(String railHexId);

	void mtr4a$clearRailHexIds();

	boolean mtr4a$hasRailHexId(String railHexId);

	String mtr4a$encodeRailIds();

	void mtr4a$decodeRailIds(String encoded);

	/** updateData 前快照（站点列表 / 名字），用于挡住不完整的客户端更新把交路清空 */
	void mtr4a$snapshotBeforeUpdate();

	void mtr4a$restoreIfIncomplete();
}
