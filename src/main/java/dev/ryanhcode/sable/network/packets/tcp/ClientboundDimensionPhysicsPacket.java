package dev.ryanhcode.sable.network.packets.tcp;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.network.tcp.SablePacketContext;
import dev.ryanhcode.sable.network.tcp.SableTCPPacket;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysics;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * mc26.3 补齐（§4.4，自 mc26.2 分支移植）：维度物理参数同步。
 * 服务端在玩家加入时把已加载的 {@code dimension_physics} 数据整包下发，
 * 客户端收到后清空本地表并按优先级重新写入，保证子关卡物理参数与服务端一致。
 */
public record ClientboundDimensionPhysicsPacket(List<DimensionPhysics> dimensionPhysics) implements SableTCPPacket {
   public static final Type<ClientboundDimensionPhysicsPacket> TYPE = new Type<>(Sable.sablePath("dimension_physics"));
   public static final StreamCodec<ByteBuf, ClientboundDimensionPhysicsPacket> CODEC = StreamCodec.composite(
      ByteBufCodecs.collection(ArrayList::new, DimensionPhysics.STREAM_CODEC),
      ClientboundDimensionPhysicsPacket::dimensionPhysics,
      ClientboundDimensionPhysicsPacket::new
   );

   @Override
   public void handle(SablePacketContext context) {
      Minecraft.getInstance().execute(() -> {
         DimensionPhysicsData.clearPhysics();
         for (DimensionPhysics dimensionPhysic : this.dimensionPhysics) {
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimensionPhysic.dimension());
            DimensionPhysicsData.putPhysics(dimension, dimensionPhysic);
         }
      });
   }

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
