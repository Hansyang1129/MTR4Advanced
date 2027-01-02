package cn.nansai.mtr4advanced.mixin.access;

import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Vehicle.class)
public interface VehicleAccess {

    @Accessor("siding")
    Siding mtr4a$getSiding();

    @Accessor("deviationSpeedAdjustment")
    double mtr4a$getDeviationSpeedAdjustment();

    /** 晚点量（毫秒）；正数 = 晚点 */
    @Accessor("deviation")
    long mtr4a$getDeviation();

    @Accessor("isClientside")
    boolean mtr4a$isClientside();


    /** 重新决定「下一站停哪」；晚点量更新后调用 */
    @Invoker("setNextStoppingIndex")
    void mtr4a$invokeSetNextStoppingIndex();


    @Invoker("isCurrentlyManual")
    boolean mtr4a$isCurrentlyManual();

    @Accessor("atoOverride")
    boolean mtr4a$isAtoOverride();

    /** 重新计算晚点量（MTR 自己的算法），用于「晚点跳过」在判定当下拿到最新值 */
    @Invoker("updateDeviation")
    void mtr4a$invokeUpdateDeviation();

    /** 把车送回侧线（原版非重复线路跑到终点时的行为） */
    @Invoker("simulateInDepot")
    void mtr4a$invokeSimulateInDepot();

    @Invoker("getTimeAlongRoute")
    long mtr4a$invokeGetTimeAlongRoute(double railProgress);

    @Accessor("sidingDepartureTime")
    void mtr4a$setSidingDepartureTime(long value);

    @Accessor("data")
    org.mtr.core.data.Data mtr4a$getData();
}
