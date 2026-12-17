package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.net.PacketRailSpeedSet;
import org.mtr.mod.Init;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在 MTR 的 Init.init() 末尾注册本模组自己的包（客户端 / 服务端通用注册）。 */
@Mixin(Init.class)
public class InitPacketMixin {

	@Inject(method = "init", at = @At("TAIL"))
	private static void mtr4a$registerPacket(CallbackInfo callbackInfo) {
		try {
			Init.REGISTRY.registerPacket(PacketRailSpeedSet.class, PacketRailSpeedSet::new);
			System.out.println("[MTR4A] registered packet PacketRailSpeedSet");
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] register rail speed packet failed: " + throwable);
		}
	}
}
