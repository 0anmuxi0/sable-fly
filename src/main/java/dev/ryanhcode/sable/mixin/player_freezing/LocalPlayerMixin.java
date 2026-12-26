package dev.ryanhcode.sable.mixin.player_freezing;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.authlib.GameProfile;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.UUID;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin extends Player implements PlayerFreezeExtension {
   protected LocalPlayerMixin(Level level, GameProfile profile) {
      super(level, profile);
   }

   @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;hasClientLoaded()Z"))
   private boolean sable$waitForSubLevel(boolean loaded) {
      UUID id = this.sable$getFrozenToSubLevel();
      if (!loaded || id == null) {
         return loaded;
      }

      SubLevelContainer container = SubLevelContainer.getContainer(this.level());
      if (container != null && container.getSubLevel(id) instanceof ClientSubLevel subLevel && subLevel.isFinalized()) {
         this.sable$teleport();
         this.sable$freezeTo(null, null);
         return true;
      }

      // The normal timeout runs in Player.tick, which is skipped while waiting.
      this.sable$tickStopFreezing();
      return this.sable$getFrozenToSubLevel() == null;
   }

   // Minecraft calls sendChanges separately after ticking the client level.
   @ModifyExpressionValue(method = "sendChanges", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;hasClientLoaded()Z"))
   private boolean sable$waitBeforeSendingMovement(boolean loaded) {
      return loaded && this.sable$getFrozenToSubLevel() == null;
   }
}
