package cn.nansai.mtr4advanced.mixin.client;

import cn.nansai.mtr4advanced.I18n;
import cn.nansai.mtr4advanced.api.VehicleSkipAnnounceAccess;
import cn.nansai.mtr4advanced.mixin.access.PersistentVehicleDataAccess;
import cn.nansai.mtr4advanced.mixin.access.VehicleSchemaAccess;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.VehicleExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 跳过停站时补一条播报：「由于晚点，本次列车不停靠 X」。
 *
 * <p>复用 MTR 自己的 {@link IDrawing#narrateOrAnnounce(String, ObjectArrayList)}，
 * 所以 TTS 与聊天栏播报都走 MTR 客户端的开关，不需要另接一套语音。</p>
 *
 * <p>触发条件：服务端判定跳过（{@code mtr4aSkipUntil} 同步到客户端）→ 列车已经发车（speed &gt; 0）
 * → 还没驶过被跳过的站台。每次跳过只播一次。</p>
 */
@Mixin(VehicleExtension.class)
public class VehicleExtensionMixin {

	@Unique
	private double mtr4a$announcedSkipUntil;

	@Unique
	private double mtr4a$announcementPatchedFor;

	@Inject(method = "simulate", at = @At("HEAD"))
	private void mtr4a$announceSkipLate(long millisElapsed, CallbackInfo callbackInfo) {
		try {
			final VehicleExtension self = (VehicleExtension) (Object) this;
			final double skipUntil = ((VehicleSkipAnnounceAccess) self.vehicleExtraData).mtr4a$getSkipUntil();
			final VehicleSchemaAccess schema = (VehicleSchemaAccess) self;
			if (skipUntil <= 0) {
				return;
			}
			final double railProgress = schema.mtr4a$getRailProgress();

			if (railProgress > skipUntil + 0.5) {
				// 已驶过被跳过的站台：MTR 的播报触发点只在车门打开时更新，跳过站不开门 →
				// 下一站的播报触发点会停在身后、永远不触发。这里按同样的公式（站尾 + 1.5 车长）补上。
				if (skipUntil != mtr4a$announcementPatchedFor) {
					mtr4a$announcementPatchedFor = skipUntil;
					final double wanted = skipUntil + self.vehicleExtraData.getTotalVehicleLength() * 1.5;
					final PersistentVehicleDataAccess persistent = (PersistentVehicleDataAccess) (Object) self.persistentVehicleData;
					if (persistent.mtr4a$getNextAnnouncementRailProgress() < wanted) {
						persistent.mtr4a$setNextAnnouncementRailProgress(wanted);
					}
				}
				return;
			}

			if (skipUntil == mtr4a$announcedSkipUntil) {
				return;
			}
			// 发车之后、还没驶过被跳过的站台才播「不停靠」
			if (schema.mtr4a$getSpeed() <= 0) {
				return;
			}
			final String stationName = self.vehicleExtraData.getNextStationName();
			if (stationName == null || stationName.isEmpty()) {
				return;
			}
			mtr4a$announcedSkipUntil = skipUntil;
			final MutableText text = I18n.text("mtr4a.announce.skip_late", stationName);
			IDrawing.narrateOrAnnounce(text.getString(), new ObjectArrayList<>(java.util.Collections.singletonList(text)));
		} catch (Throwable ignored) {
		}
	}
}
