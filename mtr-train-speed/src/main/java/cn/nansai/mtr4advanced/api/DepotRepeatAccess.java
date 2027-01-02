package cn.nansai.mtr4advanced.api;

/** 车厂「重复车场指令」扩展设置（1.2.3）：循环模式 / 累计延误 / 保持间隔。 */
public interface DepotRepeatAccess {

	/** 0 = 永久（原版，默认） / 1 = 循环次数 / 2 = 循环至结束时间 */
	int mtr4a$getRepeatMode();

	void mtr4a$setRepeatMode(int mode);

	/** 循环次数模式下的圈数（默认 1） */
	int mtr4a$getRepeatCount();

	void mtr4a$setRepeatCount(int count);

	/** 循环至结束时间的「现实时间」分钟数（0..1439），-1 = 未设置 */
	int mtr4a$getRepeatEndMinute();

	void mtr4a$setRepeatEndMinute(int minute);

	/** 是否累计延误（默认 true = 原版） */
	boolean mtr4a$isRepeatAccumulateDelay();

	void mtr4a$setRepeatAccumulateDelay(boolean value);

	/** 保持间隔秒数（0 = 关，默认） */
	int mtr4a$getRepeatHeadwaySeconds();

	void mtr4a$setRepeatHeadwaySeconds(int seconds);
}
