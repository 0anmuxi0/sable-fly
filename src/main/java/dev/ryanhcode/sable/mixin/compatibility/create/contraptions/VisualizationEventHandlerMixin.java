package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.zurrtum.create.client.flywheel.impl.visualization.VisualizationEventHandler;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.compatibility.flywheel.FlywheelCompatFabric;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={VisualizationEventHandler.class})
public class VisualizationEventHandlerMixin {
    @Inject(require = 0, method={"onEntityJoinLevel"}, at={@At(value="TAIL")})
    private static void sable$onEntityJoinLevel(Level level, Entity entity, CallbackInfo ci) {
        SubLevel subLevel = Sable.HELPER.getContaining(entity);
        if (subLevel != null) {
            FlywheelCompatFabric.createRenderInfo(level, subLevel);
        }
    }
}

