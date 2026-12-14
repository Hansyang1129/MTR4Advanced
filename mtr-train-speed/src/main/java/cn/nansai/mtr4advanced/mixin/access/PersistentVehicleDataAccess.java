package cn.nansai.mtr4advanced.mixin.access;

import org.mtr.mod.data.PersistentVehicleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读写客户端的「下一站播报触发点」，用于跳过停站后补齐播报。 */
@Mixin(PersistentVehicleData.class)
public interface PersistentVehicleDataAccess {

	@Accessor("nextAnnouncementRailProgress")
	double mtr4a$getNextAnnouncementRailProgress();

	@Accessor("nextAnnouncementRailProgress")
	void mtr4a$setNextAnnouncementRailProgress(double value);
}
