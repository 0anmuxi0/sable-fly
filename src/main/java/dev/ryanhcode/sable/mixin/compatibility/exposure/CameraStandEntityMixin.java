package dev.ryanhcode.sable.mixin.compatibility.exposure;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"io.github.mortuusars.exposure.world.entity.CameraStandEntity"})
public abstract class CameraStandEntityMixin extends Entity {
    public CameraStandEntityMixin(net.minecraft.world.entity.EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public Vec3 getEyePosition(float f) {
        return Sable.HELPER.projectOutOfSubLevel(this.level(), super.getEyePosition(f));
    }
}
