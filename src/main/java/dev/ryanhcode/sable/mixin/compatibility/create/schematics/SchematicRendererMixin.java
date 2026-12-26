package dev.ryanhcode.sable.mixin.compatibility.create.schematics;

import com.zurrtum.create.catnip.levelWrappers.SchematicLevel;
import com.zurrtum.create.client.content.schematics.client.SchematicRenderer;
import com.zurrtum.create.client.flywheel.lib.model.baked.ModelConsumer;
import dev.ryanhcode.sable.mixinterface.compatibility.create.schematics.SchematicLevelExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * mc26.3 移植：Create-Fly 26.3 的 {@code SchematicRenderer.redraw(Minecraft)} 使用
 * {@code ModelConsumer.tesselateBlock(x, y, z, level, pos, state, model, seed)} 直接渲染到
 * {@code EntityBlockSbbBuilder}，已没有 {@code ModelBlockRenderer.clearCache()} 与 PoseStack；
 * 这里改在 {@code BlockModelLighter.clearCache()} 之前把子关卡内容也画进去
 * （子关卡方块通过 {@code SchematicLevelExtension.sable$getSubLevels()} 获取，位置已含偏移）。
 */
@Mixin(value = {SchematicRenderer.class}, remap = false)
public abstract class SchematicRendererMixin {
    @Inject(require = 0, method = {"redraw"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockModelLighter;clearCache()V", remap = true))
    private void sable$drawLayer(Minecraft mc, CallbackInfo ci,
                                 @Local BlockStateModelSet blockStateModelSet,
                                 @Local ModelConsumer renderer,
                                 @Local SchematicLevel mainRenderWorld,
                                 @Local BlockPos.MutableBlockPos mutableBlockPos) {
        if (!(mainRenderWorld instanceof SchematicLevelExtension extension)) {
            return;
        }
        for (SchematicLevelExtension.SchematicSubLevel subLevel : extension.sable$getSubLevels()) {
            SchematicLevel renderWorld = subLevel.level();
            // 26.3 的 ModelConsumer 需要 BlockAndTintGetter，只有客户端侧 SchematicRenderLevel 满足
            if (renderWorld == mainRenderWorld || !(renderWorld instanceof BlockAndTintGetter tintGetter)) {
                continue;
            }
            BoundingBox subBounds = renderWorld.getBounds();
            renderWorld.renderMode = true;
            BlockPos subAnchor = renderWorld.anchor;
            for (BlockPos localPos : BlockPos.betweenClosed((int) subBounds.minX(), (int) subBounds.minY(), (int) subBounds.minZ(), (int) subBounds.maxX(), (int) subBounds.maxY(), (int) subBounds.maxZ())) {
                BlockPos pos = mutableBlockPos.setWithOffset(localPos, subAnchor);
                BlockState state = renderWorld.getBlockState(pos);
                if (state.getRenderShape() != RenderShape.MODEL) {
                    continue;
                }
                long seed = state.getSeed(pos);
                renderer.tesselateBlock(localPos.getX(), localPos.getY(), localPos.getZ(), tintGetter, pos, state, blockStateModelSet.get(state), seed);
            }
            renderWorld.renderMode = false;
        }
    }
}
