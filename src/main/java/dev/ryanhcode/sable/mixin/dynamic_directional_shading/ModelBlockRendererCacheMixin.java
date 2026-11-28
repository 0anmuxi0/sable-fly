package dev.ryanhcode.sable.mixin.dynamic_directional_shading;

import dev.ryanhcode.sable.mixinterface.dynamic_directional_shading.ModelBlockRendererCacheExtension;
import net.minecraft.client.renderer.block.BlockModelLighter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 26.3: ModelBlockRenderer.Cache moved to BlockModelLighter.Cache and keeps ThreadLocal storage.
 */
@Mixin(BlockModelLighter.Cache.class)
public class ModelBlockRendererCacheMixin implements ModelBlockRendererCacheExtension {
    @Unique
    private boolean sable$onSubLevel;

    @Override
    public void sable$setOnSubLevel(boolean onSubLevel) {
        this.sable$onSubLevel = onSubLevel;
    }

    @Override
    public boolean sable$getOnSubLevel() {
        return this.sable$onSubLevel;
    }
}
