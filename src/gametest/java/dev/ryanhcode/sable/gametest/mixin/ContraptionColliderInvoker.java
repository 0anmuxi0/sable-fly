package dev.ryanhcode.sable.gametest.mixin;

import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.content.contraptions.ContraptionCollider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ContraptionCollider.class, remap = false)
public interface ContraptionColliderInvoker {
    @Invoker("collideEntities")
    static void sable$collideEntities(AbstractContraptionEntity entity) {
        throw new AssertionError();
    }
}
