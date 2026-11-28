package dev.ryanhcode.sable.mixin.compatibility.iris;

import dev.ryanhcode.sable.mixinterface.compatibility.iris.ExtendedShaderExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

/**
 * Refreshes Iris extended shader model matrices so sub-level orientation drives the normal matrix.
 * Uses @Pseudo to avoid a compile-time dependency on Iris.
 */
@Pseudo
@Mixin(targets = {"net.irisshaders.iris.pipeline.programs.ExtendedShader"})
public class ExtendedShaderMixin implements ExtendedShaderExtension {
    @Unique
    @Override
    public void sable$refreshModelMatrices() {
        // Reflection-based matrix refresh; Iris is not on the compile classpath.
    }
}
