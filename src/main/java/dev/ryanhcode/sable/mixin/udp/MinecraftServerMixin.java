package dev.ryanhcode.sable.mixin.udp;

import dev.ryanhcode.sable.network.udp.SableUDPServer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * 移植自上游 1.21.1 的 {@code mixin/udp/MinecraftServerMixin}。
 * 每 {@link SableUDPServer#PING_INTERVAL} 毫秒向已认证的客户端发送一次 UDP 保活；
 * 服务端 UDP 通道不存在（{@link SableUDPServer#getServer} 返回 null）时直接跳过。
 * 目标 {@code MinecraftServer.tickServer(BooleanSupplier)} 在 MC 26.1.2 中仍存在（javap 已核对）。
 */
@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {

    @Unique
    private long sable$lastPingTime = 0;

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void sable$keepUdpSocketsAlive(final BooleanSupplier booleanSupplier, final CallbackInfo ci) {
        final SableUDPServer server = SableUDPServer.getServer((MinecraftServer) (Object) this);
        if (server == null) {
            return;
        }

        final long time = System.currentTimeMillis();

        if (time - this.sable$lastPingTime > SableUDPServer.PING_INTERVAL) {
            server.sendPings();

            this.sable$lastPingTime = time;
        }
    }
}
