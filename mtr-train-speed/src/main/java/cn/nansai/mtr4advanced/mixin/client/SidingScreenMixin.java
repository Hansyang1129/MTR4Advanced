package cn.nansai.mtr4advanced.mixin.client;

import cn.nansai.mtr4advanced.api.SidingMaxSpeedAccess;
import cn.nansai.mtr4advanced.mixin.access.SavedRailScreenBaseAccess;
import org.mtr.core.data.Depot;
import org.mtr.core.data.Siding;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.CheckboxWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.tool.TextCase;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.InitClient;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.screen.SidingScreen;
import cn.nansai.mtr4advanced.I18n;
import org.mtr.mod.screen.WidgetShorterSlider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 侧线界面加一块配置区，占四行：
 *
 * <pre>
 *   行 1：列车最高时速 km/h            [ 输入框 ]
 *   行 2：0 = 不限制，留空同 0
 *   行 3：[x] 跟随晚点浮动
 *   行 4：[ 复制到车场其他侧线 ]
 * </pre>
 *
 * 布局全部是相对的：
 * - 列：标签贴左边距 20，控件跟 MTR 自己那列对齐（20 + textWidth + 2）
 * - 行：以 MTR 最后一个控件 {@code sliderDwellTimeSec} 的底部为基准往下排，
 *   MTR 改布局（语言变化导致 textWidth 变化、控件增删）时这边自动跟着走，不写死坐标。
 */
@Mixin(SidingScreen.class)
public class SidingScreenMixin {

    // 语言键（文案见 assets/mtr4advanced/lang/*.json）
    @Unique
    private static final String MTR4A$KEY_LABEL = "mtr4a.gui.max_speed";

    @Unique
    private static final String MTR4A$KEY_HINT = "mtr4a.gui.max_speed.hint";

    @Unique
    private static final String MTR4A$KEY_FOLLOW = "mtr4a.gui.follow_deviation";

    @Unique
    private static final String MTR4A$KEY_COPY = "mtr4a.gui.copy_to_depot";

    /** 「复制到车场其他侧线」按钮宽度 */
    @Unique
    private static final int MTR4A$BUTTON_WIDTH = 140;

    /** 单次更新包最多塞多少条侧线（Fabric 自定义 payload 有单包上限，防止大车场整包被拒） */
    @Unique
    private static final int MTR4A$BATCH_SIZE = 40;

    /** 左边距，跟 MTR 自己的控件一致 */
    @Unique
    private static final int MTR4A$LEFT = 20;

    /** 单行控件高度 */
    @Unique
    private static final int MTR4A$ROW_HEIGHT = 20;

    /** 说明行高度（比控件行矮一点，省地方） */
    @Unique
    private static final int MTR4A$HINT_HEIGHT = 12;

    /** 和上一块 MTR 控件之间的间隙 */
    @Unique
    private static final int MTR4A$TOP_GAP = 4;

    /** MTR 的 drawText 传的是文字【顶部】，文字高 8；控件垂直居中要 +6 */
    @Unique
    private static final int MTR4A$TEXT_CENTER_OFFSET = 6;

    @Unique
    private TextFieldWidgetExtension mtr4a$textFieldMaxSpeed;

    @Unique
    private CheckboxWidgetExtension mtr4a$checkboxFollowDeviation;

    @Unique
    private ButtonWidgetExtension mtr4a$buttonCopyToDepot;

    @Unique
    private ButtonWidgetExtension mtr4a$buttonLateSkip;

    /** 晚点跳过车站模式（0 传统 / 1 停站时 / 2 实时） */
    @Unique
    private int mtr4a$lateSkipMode;

    @Inject(method = "init2", at = @At("TAIL"))
    private void mtr4a$init(CallbackInfo callbackInfo) {
        final SavedRailScreenBaseAccess access = (SavedRailScreenBaseAccess) this;
        if (!access.mtr4a$showScheduleControls()) {
            return;
        }
        final Siding siding = (Siding) access.mtr4a$getSavedRailBase();
        final int row1Y = mtr4a$row1Y();
        final int controlX = MTR4A$LEFT + access.mtr4a$getTextWidth() + 2;

        if (mtr4a$textFieldMaxSpeed == null) {
            mtr4a$textFieldMaxSpeed = new TextFieldWidgetExtension(0, 0, 0, MTR4A$ROW_HEIGHT, 4, TextCase.DEFAULT, "\\D", null);
        }
        final double current = siding == null
                ? 0
                : ((SidingMaxSpeedAccess) (Object) siding).mtr4a$getTrainMaxSpeedKilometersPerHour();
        // 输入框只接受数字，但万一存过 80.5 这类值，截断成 "80" 会在关闭时被写回成 80。
        // 整数原样显示，小数保留最多 3 位。
        if (mtr4a$textFieldMaxSpeed.getText2().isEmpty()) {
            mtr4a$textFieldMaxSpeed.setText2(mtr4a$format(current));
        }
        mtr4a$textFieldMaxSpeed.setX2(controlX);
        mtr4a$textFieldMaxSpeed.setY2(row1Y);
        mtr4a$textFieldMaxSpeed.setWidth2(60);
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$textFieldMaxSpeed));

        if (mtr4a$checkboxFollowDeviation == null) {
            mtr4a$checkboxFollowDeviation = new CheckboxWidgetExtension(
                    0, 0, MTR4A$ROW_HEIGHT, MTR4A$ROW_HEIGHT, true, value -> {
            });
            // 只在首次创建时读一次：Minecraft resize 会复用 Screen 实例重跑 init2，
            // 而 siding 的值要等 onClose2 才写回，无条件覆盖会把用户刚勾的状态清掉。
            mtr4a$checkboxFollowDeviation.setChecked(
                    siding != null && ((SidingMaxSpeedAccess) (Object) siding).mtr4a$getMaxSpeedFollowsDeviation()
            );
        }
        mtr4a$checkboxFollowDeviation.setX2(MTR4A$LEFT);
        mtr4a$checkboxFollowDeviation.setY2(mtr4a$row3Y(row1Y));
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$checkboxFollowDeviation));

        if (mtr4a$buttonCopyToDepot == null) {
            mtr4a$buttonCopyToDepot = new ButtonWidgetExtension(
                    0, 0, MTR4A$BUTTON_WIDTH, MTR4A$ROW_HEIGHT,
                    I18n.text(MTR4A$KEY_COPY), button -> mtr4a$copyToOtherSidingsInDepot()
            );
        } else {
            mtr4a$buttonCopyToDepot.setMessage2(I18n.component(MTR4A$KEY_COPY));
        }
        mtr4a$buttonCopyToDepot.setX2(MTR4A$LEFT);
        mtr4a$buttonCopyToDepot.setY2(mtr4a$row4Y(row1Y));
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonCopyToDepot));

        // 第 5 行：晚点跳过车站（传统 / 停站时 / 实时 三态循环）
        if (mtr4a$buttonLateSkip == null) {
            if (siding != null) {
                mtr4a$lateSkipMode = ((SidingMaxSpeedAccess) (Object) siding).mtr4a$getLateSkipStationMode();
            }
            mtr4a$buttonLateSkip = new ButtonWidgetExtension(
                    0, 0, MTR4A$BUTTON_WIDTH, MTR4A$ROW_HEIGHT,
                    mtr4a$lateSkipLabel(), button -> {
                mtr4a$lateSkipMode = (mtr4a$lateSkipMode + 1) % 3;
                mtr4a$buttonLateSkip.setMessage2(Text.cast(mtr4a$lateSkipLabel()));
            });
        }
        mtr4a$buttonLateSkip.setX2(MTR4A$LEFT);
        mtr4a$buttonLateSkip.setY2(mtr4a$row4Y(row1Y) + MTR4A$ROW_HEIGHT + MTR4A$TOP_GAP);
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(mtr4a$buttonLateSkip));
    }

    @Inject(method = "tick2", at = @At("TAIL"))
    private void mtr4a$tick(CallbackInfo callbackInfo) {
        if (mtr4a$textFieldMaxSpeed != null) {
            mtr4a$textFieldMaxSpeed.tick2();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void mtr4a$render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta, CallbackInfo callbackInfo) {
        final SavedRailScreenBaseAccess access = (SavedRailScreenBaseAccess) this;
        if (!access.mtr4a$showScheduleControls()) {
            return;
        }
        final int light = GraphicsHolder.getDefaultLight();
        final int row1Y = mtr4a$row1Y();
        graphicsHolder.drawText(I18n.text(MTR4A$KEY_LABEL), MTR4A$LEFT, row1Y + MTR4A$TEXT_CENTER_OFFSET, -1, false, light);
        graphicsHolder.drawText(I18n.text(MTR4A$KEY_HINT), MTR4A$LEFT, mtr4a$row2Y(row1Y), -1, false, light);
        graphicsHolder.drawText(
                I18n.text(MTR4A$KEY_FOLLOW),
                MTR4A$LEFT + 24,
                mtr4a$row3Y(row1Y) + MTR4A$TEXT_CENTER_OFFSET,
                -1, false, light
        );
    }

    @Inject(method = "onClose2", at = @At("HEAD"))
    private void mtr4a$onClose(CallbackInfo callbackInfo) {
        final SavedRailScreenBaseAccess access = (SavedRailScreenBaseAccess) this;
        if (!access.mtr4a$showScheduleControls()) {
            return;
        }
        final Siding siding = (Siding) access.mtr4a$getSavedRailBase();
        if (siding == null) {
            return;
        }
        final SidingMaxSpeedAccess sidingAccess = (SidingMaxSpeedAccess) (Object) siding;

        if (mtr4a$textFieldMaxSpeed != null) {
            double kilometersPerHour = 0;
            try {
                kilometersPerHour = Double.parseDouble(mtr4a$textFieldMaxSpeed.getText2());
            } catch (Exception ignored) {
            }
            sidingAccess.mtr4a$setTrainMaxSpeedKilometersPerHour(kilometersPerHour);
        }
        if (mtr4a$checkboxFollowDeviation != null) {
            sidingAccess.mtr4a$setMaxSpeedFollowsDeviation(mtr4a$checkboxFollowDeviation.isChecked2());
        }
        sidingAccess.mtr4a$setLateSkipStationMode(mtr4a$lateSkipMode);
    }

    /**
     * 第 1 行的 y：锚点取 MTR 自己的 {@code sliderDwellTimeSec}（界面上最后一个原生控件），
     * 排在它底部 + 间隙的位置。语言切换导致 textWidth 变化、MTR 增删控件时都会自动跟随。
     */
    @Unique
    private int mtr4a$row1Y() {
        final WidgetShorterSlider anchor = ((SavedRailScreenBaseAccess) this).mtr4a$getSliderDwellTimeSec();
        if (anchor == null) {
            // 兜底：sliderDwellTimeSec 在 MTR 4.0.4 的 SidingScreen#setButtons 里被硬编码为 y=238、高 20，
            // 这里取「238 + 行高 + 间隙」等价于锚点存在时的结果。MTR 改版后以锚点为准，这个分支只是保险。
            return 238 + MTR4A$ROW_HEIGHT + MTR4A$TOP_GAP;
        }
        final int height = anchor.getHeight2();
        return anchor.getY2() + (height > 0 ? height : MTR4A$ROW_HEIGHT) + MTR4A$TOP_GAP;
    }

    /** 整数不带小数点，小数最多 3 位（避免 80.5 显示成 80、关界面时又被写回成 80） */
    @Unique
    private static String mtr4a$format(double kilometersPerHour) {
        final double rounded = Math.round(kilometersPerHour * 1000.0) / 1000.0;
        return rounded == Math.rint(rounded)
                ? String.valueOf((long) rounded)
                : String.valueOf(rounded);
    }

    /** 第 2 行（说明文字，y 是文字顶部） */
    @Unique
    private int mtr4a$row2Y(int row1Y) {
        return row1Y + MTR4A$ROW_HEIGHT + 1;
    }

    /** 第 3 行（勾选框） */
    @Unique
    private int mtr4a$row3Y(int row1Y) {
        return row1Y + MTR4A$ROW_HEIGHT + MTR4A$HINT_HEIGHT;
    }

    /** 第 4 行（复制按钮） */
    @Unique
    private int mtr4a$row4Y(int row1Y) {
        return mtr4a$row3Y(row1Y) + MTR4A$ROW_HEIGHT;
    }

    /** 「晚点跳过车站」按钮文案（随三态变化） */
    @Unique
    private org.mtr.mapping.holder.MutableText mtr4a$lateSkipLabel() {
        return I18n.text(mtr4a$lateSkipMode == 1
                ? "mtr4a.gui.late_skip_station_at_stop"
                : mtr4a$lateSkipMode == 2
                ? "mtr4a.gui.late_skip_station_realtime"
                : "mtr4a.gui.late_skip_station_traditional");
    }

    /**
     * 把界面上当前的「列车最高时速」+「跟随晚点浮动」一次性刷到同一个车场（Depot）里的其他所有侧线。
     *
     * 走的是 MTR 自己的更新通道：改完本地对象后塞进 {@link UpdateDataRequest} 发给服务端，
     * 否则只有当前这条侧线会被 {@code SidingScreen#onClose2} 同步，其他侧线的改动不会落库。
     *
     * 注意这里是**先改本地、再发请求**，且拿不到服务端回执 —— 多人服非 OP 时服务端会直接丢包，
     * 本地却看起来是改成了。所以按钮文案只说「已提交」，详见方法末尾的说明。
     *
     * 分批发送：一条 Siding 序列化出来含 pathDistances / timeSegments 等数组，体积随线路长度增长，
     * 而 Fabric 自定义 payload 有单包上限。不分批的话大车场一旦超限，整个包被拒，
     * 连玩家自己这条都存不进去。
     */
    @Unique
    private void mtr4a$copyToOtherSidingsInDepot() {
        final SavedRailScreenBaseAccess access = (SavedRailScreenBaseAccess) this;
        final Siding siding = (Siding) access.mtr4a$getSavedRailBase();
        if (siding == null || mtr4a$buttonCopyToDepot == null) {
            return;
        }

        double kilometersPerHour = 0;
        if (mtr4a$textFieldMaxSpeed != null) {
            try {
                kilometersPerHour = Double.parseDouble(mtr4a$textFieldMaxSpeed.getText2());
            } catch (Exception ignored) {
            }
        }
        final boolean followDeviation = mtr4a$checkboxFollowDeviation != null
                && mtr4a$checkboxFollowDeviation.isChecked2();

        final SidingMaxSpeedAccess self = (SidingMaxSpeedAccess) (Object) siding;
        self.mtr4a$setTrainMaxSpeedKilometersPerHour(kilometersPerHour);
        self.mtr4a$setMaxSpeedFollowsDeviation(followDeviation);

        UpdateDataRequest request = new UpdateDataRequest(MinecraftClientData.getDashboardInstance());
        request.addSiding(siding);
        int pending = 1;
        int count = 0;
        int packets = 0;

        final Depot depot = siding.area;
        if (depot != null) {
            for (Object entry : depot.savedRails) {
                if (!(entry instanceof Siding) || entry == siding) {
                    continue;
                }
                final SidingMaxSpeedAccess other = (SidingMaxSpeedAccess) entry;
                other.mtr4a$setTrainMaxSpeedKilometersPerHour(kilometersPerHour);
                other.mtr4a$setMaxSpeedFollowsDeviation(followDeviation);
                request.addSiding((Siding) entry);
                count++;
                pending++;
                if (pending >= MTR4A$BATCH_SIZE) {
                    mtr4a$sendUpdate(request);
                    packets++;
                    request = new UpdateDataRequest(MinecraftClientData.getDashboardInstance());
                    pending = 0;
                }
            }
        }

        if (pending > 0) {
            mtr4a$sendUpdate(request);
            packets++;
        }
        // 文案必须说「已提交」而不是「已复制」：
        // 客户端这边是先改本地对象、再 sendPacketToServer，而 UpdateDataRequest#update() 的
        // UpdateDataResponse 只有服务端才拿得到 —— 客户端永远不会收到确认。
        // 多人服非 OP（或没在 dashboard 编辑模式）时服务端会直接丢包：
        // 本地显示改成功了，重进存档 / 重拉 dashboard 数据后会静默回滚。
        // 两种情况对外表现都是「按钮提示成功但实际没生效」，所以措辞要把「已发出待确认」说清楚，
        // 别让玩家以为这一下就已经落库了。
        // 顺带：分包后存在「部分成功」的中间状态（某包超时/被拒时车场里一半改了一半没改），
        // 所以要把包数一起报出来。
        mtr4a$buttonCopyToDepot.setMessage2(Text.of(
                count == 0
                        ? "该车场没有其他侧线"
                        : packets > 1
                        ? "已提交 " + count + " 条（" + packets + " 包）"
                        : "已提交 " + count + " 条，等待服务端确认"
        ));
    }

    @Unique
    private static void mtr4a$sendUpdate(UpdateDataRequest request) {
        InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(request));
    }
}
