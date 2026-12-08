package dev.lumenmc.waypoints.net;

import dev.lumenmc.waypoints.api.remote.Remote;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/** Shared stream codecs for the LumenWaypoints network channel. Every string has a hard length cap. */
public final class WireCodecs {
    private WireCodecs() {
    }

    public static final int MAX_LIST = 512;

    public static final StreamCodec<ByteBuf, Remote> REMOTE = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), Remote::id,
            ByteBufCodecs.stringUtf8(32), Remote::name,
            ByteBufCodecs.VAR_INT, Remote::x,
            ByteBufCodecs.VAR_INT, Remote::y,
            ByteBufCodecs.VAR_INT, Remote::z,
            ByteBufCodecs.stringUtf8(64), Remote::dimension,
            ByteBufCodecs.INT, Remote::color,
            ByteBufCodecs.stringUtf8(8), Remote::icon,
            Remote::new);

    public static final StreamCodec<ByteBuf, List<Remote>> REMOTE_LIST = REMOTE.apply(ByteBufCodecs.list(MAX_LIST));
}
