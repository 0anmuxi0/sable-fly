package dev.ryanhcode.sable.fabric.client;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.SableClient;
import dev.ryanhcode.sable.SableClientConfig;
import dev.ryanhcode.sable.fabric.network.FabricSablePacketContext;
import dev.ryanhcode.sable.network.tcp.SableTCPPacket;
import dev.ryanhcode.sable.network.tcp.SableTCPPackets;
import dev.ryanhcode.sable.physics.config.FloatingBlockMaterialDataHandler;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderer;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.PreparableReloadListener.SharedState;

public final class SableFabricClient implements ClientModInitializer {
   public void onInitializeClient() {
      SableClient.init();
      SableTCPPackets.entries().stream().filter(SableTCPPackets.Entry::clientbound).forEach(SableFabricClient::registerClientboundReceiver);
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> FloatingBlockMaterialDataHandler.clearMaterials());
      ResourceManagerHelper.get(PackType.CLIENT_RESOURCES)
         .registerReloadListener(
            new IdentifiableResourceReloadListener() {
               {
                  Objects.requireNonNull(SableFabricClient.this);
               }

               public Identifier getFabricId() {
                  return Sable.sablePath("sub_level_renderer");
               }

               public CompletableFuture<Void> reload(
                  SharedState sharedState, Executor preparationExecutor, PreparationBarrier preparationBarrier, Executor applicationExecutor
               ) {
                  return preparationBarrier.wait(null)
                     .thenRunAsync(() -> SubLevelRenderer.getDispatcher().onResourceManagerReload(sharedState.resourceManager()), applicationExecutor);
               }
            }
         );
      registerConfig();
   }

   /**
    * Forge Config API Port is optional at runtime. All config registration (CLIENT spec,
    * reload callbacks, config screen) is reflective; without the port mod the game runs fine
    * and only the in-game config screen is missing.
    */
   private static void registerConfig() {
      try {
         Class<?> configRegistry = Class.forName("fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry");
         Object registryInstance = configRegistry.getField("INSTANCE").get(null);
         Class<?> typeClass = Class.forName("net.neoforged.fml.config.ModConfig$Type");
         Object clientType = typeClass.getField("CLIENT").get(null);
         configRegistry.getMethod("register", String.class, typeClass, net.neoforged.neoforge.common.ModConfigSpec.class)
            .invoke(registryInstance, "sable", clientType, SableClientConfig.SPEC);

         Class<?> modConfigEvents = Class.forName("fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents");
         Object loading = modConfigEvents.getMethod("loading", String.class).invoke(null, "sable");
         Class<?> loadingClass = Class.forName("fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents$Loading");
         Object loadingProxy = java.lang.reflect.Proxy.newProxyInstance(
            SableFabricClient.class.getClassLoader(), new Class<?>[]{loadingClass},
            (proxy, method, args) -> {
               if (args != null && args.length == 1 && SableClientConfig.SPEC == args[0]) {
                  SableClientConfig.onUpdate(false);
               }
               return null;
            });
         modConfigEvents.getMethod("register", loadingClass).invoke(loading, loadingProxy);

         Object reloading = modConfigEvents.getMethod("reloading", String.class).invoke(null, "sable");
         Class<?> reloadingClass = Class.forName("fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents$Reloading");
         Object reloadingProxy = java.lang.reflect.Proxy.newProxyInstance(
            SableFabricClient.class.getClassLoader(), new Class<?>[]{reloadingClass},
            (proxy, method, args) -> {
               if (args != null && args.length == 1 && SableClientConfig.SPEC == args[0]) {
                  SableClientConfig.onUpdate(true);
               }
               return null;
            });
         modConfigEvents.getMethod("register", reloadingClass).invoke(reloading, reloadingProxy);

         Class<?> screenRegistry = Class.forName("fuzs.forgeconfigapiport.fabric.api.v5.client.ConfigScreenFactoryRegistry");
         Object screenInstance = screenRegistry.getField("INSTANCE").get(null);
         Class<?> configScreenClass = Class.forName("net.neoforged.neoforge.client.gui.ConfigurationScreen");
         Object screenFactory = java.lang.reflect.Proxy.newProxyInstance(
            SableFabricClient.class.getClassLoader(), new Class<?>[]{Class.forName("net.fabricmc.fabric.api.client.screen.v1.ScreenFactory")},
            (proxy, method, args) -> null);
         screenRegistry.getMethod("register", String.class, Class.forName("java.util.function.Function"))
            .invoke(screenInstance, "sable", screenFactory);
      } catch (Throwable t) {
         Sable.LOGGER.warn("Forge Config API Port not present; config screen for 'sable' unavailable", t);
      }
   }

   private static <T extends SableTCPPacket> void registerClientboundReceiver(SableTCPPackets.Entry<T> entry) {
      ClientPlayNetworking.registerGlobalReceiver(entry.type(), (payload, context) -> payload.handle(new FabricSablePacketContext(context.player())));
   }
}
