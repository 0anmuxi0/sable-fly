package dev.ryanhcode.sable.mixin.compatibility.create.hose_pulley;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.content.fluids.hosePulley.HosePulleyFluidHandler;
import com.zurrtum.create.content.fluids.transfer.FluidDrainingBehaviour;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.Sable;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * mc26.3 移植：上游 1.21.1 注入的 {@code drainInternal}/{@code getFluidInTank} 在 Create-Fly 26.3
 * 已重构为 {@code getStack(int)}（直接通过 {@code rootPosGetter.get()} 调用 {@code pullNext}/
 * {@code getDrainableFluid}）。这里保持同样语义：每帧在 HEAD 重新计算子关卡内的有效抽取位置，
 * 再把该方法内所有 {@code rootPosGetter.get()} 调用重定向到该位置。
 */
@Mixin(value = {HosePulleyFluidHandler.class})
public abstract class HosePulleyFluidHandlerMixin {
    @Shadow
    protected FluidDrainingBehaviour drainer;

    @Shadow
    protected Supplier<BlockPos> rootPosGetter;

    @Unique
    private BlockPos sable$lastValidPos;

    @Inject(require = 0, method = {"getStack"}, at = {@At(value = "HEAD")})
    public void sable$updateLastValidPos(int slot, CallbackInfoReturnable<FluidStack> cir) {
        if (slot != 1) {
            return;
        }
        ActiveSableCompanion helper = Sable.HELPER;
        Level level = drainer.getLevel();
        BlockPos root = rootPosGetter.get();
        this.sable$lastValidPos = helper.runIncludingSubLevels(level, Vec3.atCenterOf(root), true, helper.getContaining(level, root), (subLevel, pos) -> {
            if (sable$hasFluid(level, pos)) {
                // 与上游一致：加入 1.5 格容差，避免在流体边缘来回抖动，同时仍允许大跨度跳转。
                if (this.sable$lastValidPos == null || this.sable$lastValidPos.distSqr(pos) > 2.25) {
                    return pos;
                }
                return this.sable$lastValidPos;
            }
            return null;
        });
    }

    @WrapOperation(require = 0, method = {"getStack"}, at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
    public Object sable$modifyRootPos(Supplier<?> instance, Operation<Object> original) {
        if (instance == (Object) this.rootPosGetter && this.sable$lastValidPos != null) {
            return this.sable$lastValidPos;
        }
        return original.call(instance);
    }

    @Unique
    private static boolean sable$hasFluid(Level level, BlockPos pos) {
        return !level.getFluidState(pos).isEmpty();
    }
}
