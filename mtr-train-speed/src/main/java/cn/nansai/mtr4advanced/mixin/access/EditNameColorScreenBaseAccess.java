package cn.nansai.mtr4advanced.mixin.access;

import org.mtr.core.data.NameColorDataBase;
import org.mtr.mod.screen.EditNameColorScreenBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取编辑界面正在编辑的数据对象（车厂界面用它拿 Depot）。 */
@Mixin(EditNameColorScreenBase.class)
public interface EditNameColorScreenBaseAccess {

	@Accessor("data")
	NameColorDataBase mtr4a$getEditingData();
}
