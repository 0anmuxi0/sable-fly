package dev.ryanhcode.sable.mixin.udp;

import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.SableClient;
import dev.ryanhcode.sable.mixinterface.udp.ConnectionExtension;
import dev.ryanhcode.sable.network.udp.SableUDPPacket;
import dev.ryanhcode.sable.network.udp.handler.SableUDPChannelHandlerClient;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollDatagramChannel;
import io.netty.channel.local.LocalChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

/**
 * 移植自上游 1.21.1 的 {@code mixin/udp/ConnectionMixin}，并按 MC 26.1.2 的 yarn 命名做了适配：
 * <ul>
 *   <li>{@code Connection.connect(InetSocketAddress, EventLoopGroupHolder, Connection)}：
 *       26.x 不再有 {@code NETWORK_WORKER_GROUP / NETWORK_EPOLL_WORKER_GROUP} 静态字段，
 *       而是把 {@link EventLoopGroupHolder} 作为参数传入，这里直接复用它的 {@code eventLoopGroup()}，
 *       保证 UDP 通道与原 TCP 通道跑在同一组 EventLoop 上。</li>
 *   <li>{@code Connection.connectToLocalServer(SocketAddress)}：26.x 不再接收 {@code Connection} 参数，
 *       而是内部创建并返回，因此改为在 TAIL 读取 {@link CallbackInfoReturnable#getReturnValue()}。</li>
 * </ul>
 * 本 mixin 让 {@link Connection} 实现 {@link ConnectionExtension}，供
 * {@link SableUDPChannelHandlerClient} / 服务端 {@code SableUDPServer} 存取 UDP 通道。
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin implements ConnectionExtension {

    @Unique
    private Channel sable$udpChannel = null;

    @Override
    public void sable$setUDPChannel(final Channel channel) {
        this.sable$udpChannel = channel;
    }

    @Override
    public Channel sable$getUDPChannel() {
        return this.sable$udpChannel;
    }

    @Inject(method = "disconnect(Lnet/minecraft/network/DisconnectionDetails;)V", at = @At("TAIL"))
    private void sable$onDisconnect(final DisconnectionDetails disconnectionDetails, final CallbackInfo ci) {
        final Channel channel = this.sable$udpChannel;
        if (channel != null && channel.isOpen()) {
            this.sable$udpChannel = null;

            channel.close().awaitUninterruptibly().addListener((x) -> {
                if (x.isSuccess()) {
                    Sable.LOGGER.info("Closed UDP channel!");
                } else {
                    Sable.LOGGER.info("Failed to close UDP channel", x.cause());
                }
            });
        }
    }

    @Inject(method = "connect(Ljava/net/InetSocketAddress;Lnet/minecraft/server/network/EventLoopGroupHolder;Lnet/minecraft/network/Connection;)Lio/netty/channel/ChannelFuture;", at = @At("TAIL"))
    private static void sable$connect(final InetSocketAddress inetSocketAddress, final EventLoopGroupHolder eventLoopGroupHolder, final Connection connection, final CallbackInfoReturnable<ChannelFuture> cir) {
        final boolean useNativeTransport = SableClient.useNativeTransport();
        final InetSocketAddress address = inetSocketAddress;

        final Class<? extends Channel> channelClass;
        if (Epoll.isAvailable() && useNativeTransport) {
            channelClass = EpollDatagramChannel.class;
        } else {
            channelClass = NioDatagramChannel.class;
        }
        final EventLoopGroup eventLoopGroup = eventLoopGroupHolder.eventLoopGroup();

        Sable.LOGGER.info("Starting remote client UDP channel future");

        final ChannelFuture channelFuture = new Bootstrap().group(eventLoopGroup).handler(new ChannelInitializer<>() {
                    @Override
                    protected void initChannel(final Channel channel) {
                        channel.config().setOption(ChannelOption.SO_KEEPALIVE, true);
                        SableUDPPacket.configureSerialization(channel.pipeline(), PacketFlow.CLIENTBOUND, false, null);
                        ConnectionMixin.sable$setupChannel(channel, connection);
                    }
                })
                .channel(channelClass)
                .connect(address.getAddress(), address.getPort());

        channelFuture.syncUninterruptibly();
    }

    @Inject(method = "connectToLocalServer(Ljava/net/SocketAddress;)Lnet/minecraft/network/Connection;", at = @At("TAIL"))
    private static void sable$connectToLocalServer(final SocketAddress socketAddress, final CallbackInfoReturnable<Connection> cir) {
        final Connection connection = cir.getReturnValue();
        Sable.LOGGER.info("Starting local client UDP channel future");

        final ChannelFuture channelFuture = new Bootstrap().group(EventLoopGroupHolder.local().eventLoopGroup()).handler(new ChannelInitializer<>() {
            @Override
            protected void initChannel(final Channel channel) {
                SableUDPPacket.configureInMemoryPipeline(channel.pipeline(), PacketFlow.CLIENTBOUND);
                ConnectionMixin.sable$setupChannel(channel, connection);
            }
        }).channel(LocalChannel.class).connect(socketAddress).syncUninterruptibly();

        channelFuture.syncUninterruptibly();
    }

    @Unique
    private static void sable$setupChannel(final Channel channel, final Connection connection) {
        final ChannelPipeline pipeline = channel.pipeline();
        pipeline.addLast(new SableUDPChannelHandlerClient(connection));
    }

}
