package dev.ryanhcode.sable.mixin.compatibility.create.super_glue;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.LevelEntityGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value={Level.class})
public interface LevelAccessor {
    @Invoker
    public LevelEntityGetter<Entity> invokeGetEntities();
}

