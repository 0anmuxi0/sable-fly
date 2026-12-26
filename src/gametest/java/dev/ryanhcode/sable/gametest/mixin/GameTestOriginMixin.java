package dev.ryanhcode.sable.gametest.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.gametest.framework.GameTestServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameTestServer.class)
abstract class GameTestOriginMixin {
    // Vanilla picks coordinates up to 15 million. Keep sub-block precision for the f32 physics backend.
    // Set sable.test.vanillaOrigin to reproduce far-world precision failures separately.
    @ModifyExpressionValue(method = "startTests", require = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextIntBetweenInclusive(II)I"))
    private int sable$physicsTestOrigin(int coordinate) {
        return Boolean.getBoolean("sable.test.vanillaOrigin") ? coordinate : coordinate % 256;
    }
}
