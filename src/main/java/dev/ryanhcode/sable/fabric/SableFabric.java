package dev.ryanhcode.sable.fabric;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.SableCommonEvents;
import dev.ryanhcode.sable.SableConfig;
import dev.ryanhcode.sable.SableServerConfig;
import dev.ryanhcode.sable.command.SableCommand;
import dev.ryanhcode.sable.command.argument.SubLevelSelectorModifiers;
import dev.ryanhcode.sable.fabric.network.FabricSablePacketContext;
import dev.ryanhcode.sable.index.SableAttributes;
import dev.ryanhcode.sable.index.SableTicketTypes;
import dev.ryanhcode.sable.network.tcp.SablePacketSink;
import dev.ryanhcode.sable.network.tcp.SableTCPPacket;
import dev.ryanhcode.sable.network.tcp.SableTCPPackets;
import dev.ryanhcode.sable.physics.config.FloatingBlockMaterialDataHandler;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertiesDefinitionLoader;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import fuzs.forgeconfigapiport.fabric.api.v6.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.fml.config.ModConfig.Type;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SyncDataPackContents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.packs.PackType;

public final class SableFabric implements ModInitializer {
   public void onInitialize() {
      SableTicketTypes.SUB_LEVEL_LOADED = new TicketType(0L, 6);
      Sable.init();
      SableTCPPackets.entries().forEach(SableFabric::registerPacket);
      CommandRegistrationCallback.EVENT
         .register((CommandRegistrationCallback)(dispatcher, registryAccess, environment) -> SableCommand.register(dispatcher, registryAccess));
      SubLevelSelectorModifiers.registerModifiers();
      SableAttributes.PUNCH_STRENGTH = Registry.registerForHolder(
         BuiltInRegistries.ATTRIBUTE, Sable.sablePath("player.sub_level_punch_strength"), SableAttributes.PUNCH_STRENGTH_ATTRIBUTE
      );
      SableAttributes.PUNCH_COOLDOWN = Registry.registerForHolder(
         BuiltInRegistries.ATTRIBUTE, Sable.sablePath("player.sub_level_punch_cooldown"), SableAttributes.PUNCH_COOLDOWN_ATTRIBUTE
      );
      SableAttributes.register();
      ResourceManagerHelper helper = ResourceManagerHelper.get(PackType.SERVER_DATA);
      helper.registerReloadListener(new ResourceReloadDelegate(PhysicsBlockPropertiesDefinitionLoader.ID, PhysicsBlockPropertiesDefinitionLoader.INSTANCE));
      helper.registerReloadListener(new ResourceReloadDelegate(DimensionPhysicsData.ReloadListener.ID, DimensionPhysicsData.ReloadListener.INSTANCE));
      helper.registerReloadListener(
         new ResourceReloadDelegate(FloatingBlockMaterialDataHandler.ReloadListener.ID, FloatingBlockMaterialDataHandler.ReloadListener.INSTANCE)
      );
      ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS
         .register((SyncDataPackContents)(player, joined) -> SableCommonEvents.syncDataPacket(SablePacketSink.player(player)));
      // Keep the existing file names now that v6 calls these scopes LOCAL and SYNCED.
      ConfigRegistry.INSTANCE.register("sable", Type.LOCAL, SableConfig.SPEC, "sable-common.toml");
      ConfigRegistry.INSTANCE.register("sable", Type.SYNCED, SableServerConfig.SPEC, "sable-server.toml");
   }

   private static <T extends SableTCPPacket> void registerPacket(SableTCPPackets.Entry<T> entry) {
      if (entry.clientbound()) {
         PayloadTypeRegistry.clientboundPlay().register(entry.type(), entry.codec());
      } else {
         PayloadTypeRegistry.serverboundPlay().register(entry.type(), entry.codec());
         ServerPlayNetworking.registerGlobalReceiver(entry.type(), (payload, context) -> payload.handle(new FabricSablePacketContext(context.player())));
      }
   }
}
