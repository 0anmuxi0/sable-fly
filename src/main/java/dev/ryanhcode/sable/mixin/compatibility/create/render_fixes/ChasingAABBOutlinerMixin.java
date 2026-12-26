package dev.ryanhcode.sable.mixin.compatibility.create.render_fixes;

import com.zurrtum.create.client.catnip.outliner.ChasingAABBOutline;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value={ChasingAABBOutline.class})
public class ChasingAABBOutlinerMixin {
    @Inject(require = 0, method={"interpolateBBs"}, at={@At(value="HEAD")}, remap=false, cancellable=true)
    private static void sable$bbDistanceCheck(AABB current, AABB target, float pt, CallbackInfoReturnable<AABB> cir) {
        if (current.getCenter().distanceTo(target.getCenter()) > 100.0) {
            cir.setReturnValue(target);
        }
    }
}

