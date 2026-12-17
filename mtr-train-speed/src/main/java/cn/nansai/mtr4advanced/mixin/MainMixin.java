package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.ServerDataHolder;
import org.mtr.core.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 捕获服务端核心 Main 实例，供「交路×轨道限速」包在服务端查交路使用。 */
@Mixin(Main.class)
public class MainMixin {

	@Inject(method = "<init>", at = @At("TAIL"))
	private void mtr4a$capture(CallbackInfo callbackInfo) {
		ServerDataHolder.main = (Main) (Object) this;
	}
}
