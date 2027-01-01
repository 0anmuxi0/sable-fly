package dev.ryanhcode.sable.mixin.sublevel_render.impl.vanilla;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShaderManager.class)
public class ShaderManagerMixin {
   @ModifyExpressionValue(method = "loadInclude", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
   private static String sable$extendTerrainUniform(String source, Identifier file) {
      if (file.equals(Identifier.withDefaultNamespace("shaders/include/terrainglobals.glsl"))) {
         return source.replace("ivec2 TextureSize;", "ivec2 TextureSize;\n    float SableSkyLightScale;");
      }
      return source;
   }

   @ModifyExpressionValue(method = "loadShader", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
   private static String sable$scaleTerrainSkyLight(String source, Identifier file) {
      if (file.equals(Identifier.withDefaultNamespace("shaders/core/terrain.vsh"))) {
         return source.replace("sample_lightmap(Sampler2, UV2)",
            "sample_lightmap(Sampler2, ivec2(UV2.x, int(float(UV2.y) * SableSkyLightScale)))");
      }
      return source;
   }
}
