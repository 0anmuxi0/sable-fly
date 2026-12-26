package dev.ryanhcode.sable;

import dev.ryanhcode.sable.network.client.SableClientNetworkEventLoop;
import dev.ryanhcode.sable.render.water_occlusion.WaterOcclusionRenderer;
import net.minecraft.client.Minecraft;

public class SableClient {
   public static SableClientNetworkEventLoop NETWORK_EVENT_LOOP = new SableClientNetworkEventLoop();
   public static WaterOcclusionRenderer WATER_OCCLUSION_RENDERER = new WaterOcclusionRenderer();

   public static void init() {
   }

   public static boolean useNativeTransport() {
      Minecraft client = Minecraft.getInstance();
      return client.options.useNativeTransport();
   }
}
