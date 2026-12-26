package dev.ryanhcode.sable.mixin.udp;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.network.udp.SableUDPServer;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 移植自上游 1.21.1 的 {@code mixin/udp/PlayerListMixin}。
 * 玩家进入服务器时（{@code placeNewPlayer} 内第一次 {@code send(Packet)} 之后）发送 UDP 认证包，
 * 以期客户端回传 {@code SableUDPAuthenticationPacket}。
 * <p>注意：MC 26.1.2 中 {@code send(Packet)} 实际声明在 {@code ServerCommonPacketListenerImpl}，
 * 但 {@code placeNewPlayer} 字节码里的 INVOKEVIRTUAL 所有者仍是 {@code ServerGamePacketListenerImpl}
 * （javap -c 已核对），因此注入目标字符串与上游保持一致。
 */
@Mixin(PlayerList.class)
public class PlayerListMixin {

    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V", ordinal = 0, shift = At.Shift.AFTER))
    private void sable$onPlayerJoin(final Connection connection, final ServerPlayer serverPlayer, final CommonListenerCookie commonListenerCookie, final CallbackInfo ci) {
        // 26.x 的 ServerPlayer 不再有 getServer()，与 network/udp/SableUDPServer 保持一致改用 level().getServer()
        final MinecraftServer minecraftServer = serverPlayer.level().getServer();
        if (minecraftServer == null) {
            return;
        }
        final SableUDPServer server = SableUDPServer.getServer(minecraftServer);

        if (server == null) {
            return;
        }

        Sable.LOGGER.info("Beginning attempted authentication with player {}", serverPlayer.getName().getString());
        server.beginAuthentication(serverPlayer);
    }

}
