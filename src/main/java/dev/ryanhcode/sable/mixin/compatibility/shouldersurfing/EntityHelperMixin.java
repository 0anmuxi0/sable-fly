package dev.ryanhcode.sable.mixin.compatibility.shouldersurfing;

import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {"com.github.exopandora.shouldersurfing.api.util.EntityHelper"})
public class EntityHelperMixin {
    @ModifyVariable(require = 0, method = {"lookAtTarget"}, at = {@At("HEAD")}, index = 1, argsOnly = true)
    private static Vec3 modifyTarget(Vec3 original, LocalPlayer player) {
        return Sable.HELPER.projectOutOfSubLevel(player.level(), original);
    }
}
