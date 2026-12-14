package org.sreeion.solsticecycle.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.sreeion.solsticecycle.Config;
import org.sreeion.solsticecycle.Main;

/**
 * Server → client sync of the SERVER-type mod config. The client has no loaded
 * copy of the server config, so the effective values are applied directly to
 * {@link Config}'s runtime fields on receipt.
 */
public record ConfigSyncPayload(boolean seasonalDaylight, boolean seasonalSunAngle,
                                String latitudePreset, double customLatitude)
        implements CustomPacketPayload {

    public static final Type<ConfigSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Main.MODID, "config_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBoolean(payload.seasonalDaylight);
                buf.writeBoolean(payload.seasonalSunAngle);
                ByteBufCodecs.STRING_UTF8.encode(buf, payload.latitudePreset);
                buf.writeDouble(payload.customLatitude);
            },
            buf -> new ConfigSyncPayload(
                    buf.readBoolean(),
                    buf.readBoolean(),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    buf.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ConfigSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Config.applyServerSync(
                payload.seasonalDaylight(), payload.seasonalSunAngle(),
                payload.latitudePreset(), payload.customLatitude()));
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, ConfigSyncPayload::handle);
    }
}
