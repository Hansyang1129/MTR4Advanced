package cn.nansai.mtr4advanced.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import org.mtr.mapping.holder.Screen;

/** ModMenu 入口：在模组列表里给 MTR4 Advanced 一个「设置」按钮（HUD 开关 / P·B 参考档位等）。 */
public class ModMenuIntegration implements ModMenuApi {

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> new ConfigScreen(new Screen(parent));
	}
}
