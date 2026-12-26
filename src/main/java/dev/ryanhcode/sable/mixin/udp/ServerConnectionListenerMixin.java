package dev.ryanhcode.sable.mixin.udp;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.SableConfig;
import dev.ryanhcode.sable.mixinterface.udp.ServerConnectionListenerExtension;
import dev.ryanhcode.sable.network.udp.SableUDPPacket;
import dev.ryanhcode.sable.network.udp.SableUDPServer;
import dev.ryanhcode.sable.network.udp.handler.SableUDPChannelHandlerServer;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollDatagramChannel;
import io.netty.channel.local.LocalAddress;
import io.netty.channel.local.LocalServerChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.server.network.ServerConnectionListener;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.InetAddress;
import java.net.SocketAddress;
import java.util.List;

/**
 * 移植自上游 1.21.1 的 {@code mixin/udp/ServerConnectionListenerMixin}，并按 MC 26.1.2 适配：
 * <ul>
 *   <li>26.x 的 {@code ServerConnectionListener} 不再有 {@code SERVER_EVENT_GROUP / SERVER_EPOLL_EVENT_GROUP}，
 *       改为通过 {@link EventLoopGroupHolder#remote(boolean)} / {@link EventLoopGroupHolder#local()}
 *       获取 EventLoop 组，与原版 {@code startTcpServerListener} 的做法保持一致。</li>
 *   <li>{@code isEpollEnabled()} 在 26.x 改名为 {@code useNativeTransport()}。</li>
 * </ul>
 * 本 mixin 让 {@link ServerConnectionListener} 实现 {@link ServerConnectionListenerExtension}，
 * 使 {@link SableUDPServer#getServer(MinecraftServer)} 能拿到真实实例（此前因无人实现该接口而恒返回 null）。
 */
@Mixin(ServerConnectionListener.class)
public class ServerConnectionListenerMixin implements ServerConnectionListenerExtension {

    @Shadow
    @Final
    private List<ChannelFuture> channels;

    @Shadow
    @Final
    private MinecraftServer server;

    @Unique
    private SableUDPServer sable$server = null;

    @Inject(method = "startTcpServerListener", at = @At("HEAD"))
    private void sable$startTcpServerListener(final InetAddress inetAddress, final int port, final CallbackInfo ci) {
        boolean udpDisabled;
        try {
            udpDisabled = SableConfig.DISABLE_UDP_PIPELINE.get();
        } catch (final IllegalStateException notLoadedYet) {
            // 配置可能尚未加载（世界加载早于配置加载时）：按默认值（不禁用）继续
            udpDisabled = false;
        }
        if (udpDisabled) {
            return;
        }

        synchronized (this.channels) {
            final EventLoopGroupHolder eventLoopGroupHolder = EventLoopGroupHolder.remote(this.server.useNativeTransport());
            final Class<? extends Channel> channelClass;
            if (Epoll.isAvailable() && this.server.useNativeTransport()) {
                channelClass = EpollDatagramChannel.class;
            } else {
                channelClass = NioDatagramChannel.class;
            }

            Sable.LOGGER.info("Adding UDP server channel future");

            this.channels.add(new Bootstrap()
                    .channel(channelClass)
                    .option(ChannelOption.SO_BROADCAST, true)
                    .handler(new ChannelInitializer<>() {
                        @Override
                        protected void initChannel(final Channel channel) {
                            SableUDPPacket.configureSerialization(channel.pipeline(), PacketFlow.SERVERBOUND, false, null);
                            ServerConnectionListenerMixin.this.sable$setupChannel(channel);
                        }
                    })
                    .group(eventLoopGroupHolder.eventLoopGroup())
                    .localAddress(inetAddress, port)
                    .bind()
                    .syncUninterruptibly());
        }
    }

    @Inject(method = "startMemoryChannel", at = @At("TAIL"))
    private void sable$startMemoryChannel(final CallbackInfoReturnable<SocketAddress> cir) {
        boolean udpDisabled;
        try {
            udpDisabled = SableConfig.DISABLE_UDP_PIPELINE.get();
        } catch (final IllegalStateException notLoadedYet) {
            // 配置可能尚未加载（世界加载早于配置加载时）：按默认值（不禁用）继续
            udpDisabled = false;
        }
        if (udpDisabled) {
            return;
        }

        synchronized (this.channels) {
            Sable.LOGGER.info("Adding local UDP server channel future");

            this.channels.add(new Bootstrap()
                    .channel(LocalServerChannel.class)
                    .option(ChannelOption.SO_BROADCAST, true)
                    .handler(new ChannelInitializer<>() {
                        @Override
                        protected void initChannel(final Channel channel) {
                            SableUDPPacket.configureInMemoryPipeline(channel.pipeline(), PacketFlow.SERVERBOUND);
                            ServerConnectionListenerMixin.this.sable$setupChannel(channel);
                        }
                    })
                    .group(EventLoopGroupHolder.local().eventLoopGroup())
                    .localAddress(LocalAddress.ANY)
                    .bind()
                    .syncUninterruptibly());
        }
    }

    @Unique
    private void sable$setupChannel(final Channel channel) {
        final ChannelPipeline pipeline = channel.pipeline();

        pipeline.addLast(new SableUDPChannelHandlerServer(this.server, (ServerConnectionListener) (Object) this));
    }

    @Inject(method = "stop", at = @At("TAIL"))
    private void sable$stop(final CallbackInfo ci) {
        this.sable$server = null;
    }

    @Override
    public void sable$setupUDPServer(final Channel channel) {
        this.sable$server = new SableUDPServer(this.server, channel);
    }

    @Override
    @Nullable
    public SableUDPServer sable$getServer() {
        return this.sable$server;
    }
}
