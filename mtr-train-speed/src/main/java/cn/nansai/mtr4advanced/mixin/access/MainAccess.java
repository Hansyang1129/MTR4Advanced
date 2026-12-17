package cn.nansai.mtr4advanced.mixin.access;

import org.mtr.core.Main;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Main.class)
public interface MainAccess {

	@Accessor("simulators")
	ObjectImmutableList<Simulator> mtr4a$getSimulators();
}
