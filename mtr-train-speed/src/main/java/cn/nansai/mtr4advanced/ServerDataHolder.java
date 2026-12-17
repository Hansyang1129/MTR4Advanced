package cn.nansai.mtr4advanced;

import org.mtr.core.Main;

/** 服务端拿到的 MTR 核心 Main 实例（在 Main 构造完成时由 MainMixin 写入）。 */
public final class ServerDataHolder {

	public static volatile Main main;

	private ServerDataHolder() {
	}
}
