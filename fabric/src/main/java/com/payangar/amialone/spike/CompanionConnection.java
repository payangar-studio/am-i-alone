package com.payangar.amialone.spike;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.jspecify.annotations.Nullable;

/** SPIKE: the connection of the active form, nobody at the other end; what is sent is dropped. */
final class CompanionConnection extends Connection {
    private CompanionConnection() {
        super(PacketFlow.SERVERBOUND);
    }

    static CompanionConnection create() {
        CompanionConnection connection = new CompanionConnection();
        new EmbeddedChannel(connection);
        return connection;
    }

    @Override
    public void send(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush) {}
}
