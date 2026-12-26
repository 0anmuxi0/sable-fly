package dev.ryanhcode.sable.mixin.command;

import dev.ryanhcode.sable.api.command.SubLevelArgumentType;
import dev.ryanhcode.sable.command.Vec3ArgumentAbsolute;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.SerializableArgumentTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SerializableArgumentTypes.class)
public abstract class ArgumentTypeInfosMixin {
   @Inject(method = "bootstrap(Lnet/minecraft/core/WritableRegistry;)V", at = @At("TAIL"), require = 1)
   private static void sable$bootstrap(WritableRegistry<SerializableArgument.Type<?>> registry, CallbackInfo ci) {
      Registry.register(registry, "sable:sub_level", SubLevelArgumentType.TYPE);
      Registry.register(registry, "sable:vec3_absolute", Vec3ArgumentAbsolute.TYPE);
   }
}
