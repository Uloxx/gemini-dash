package com.blockdash;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public class BlockDashMod implements ModInitializer {
    public static final String MOD_ID = "blockdash";
    public static final BlockDashManager MANAGER = new BlockDashManager();

    public record StartPayload(boolean practiceMode, int speedLevel) implements CustomPacketPayload {
        public static final Type<StartPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MOD_ID, "start"));
        public static final StreamCodec<FriendlyByteBuf, StartPayload> CODEC = StreamCodec.of(
                (buf, val) -> {
                    buf.writeBoolean(val.practiceMode);
                    buf.writeInt(val.speedLevel);
                },
                buf -> new StartPayload(buf.readBoolean(), buf.readInt())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record StopPayload() implements CustomPacketPayload {
        public static final Type<StopPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MOD_ID, "stop"));
        public static final StreamCodec<FriendlyByteBuf, StopPayload> CODEC = StreamCodec.of(
                (buf, val) -> {},
                buf -> new StopPayload()
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(StartPayload.TYPE, StartPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StopPayload.TYPE, StopPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(StartPayload.TYPE, (payload, context) -> {
            context.server().execute(() ->
                    MANAGER.startGame(context.player(), payload.practiceMode(), payload.speedLevel())
            );
        });

        ServerPlayNetworking.registerGlobalReceiver(StopPayload.TYPE, (payload, context) -> {
            context.server().execute(() ->
                    MANAGER.stopGame(context.player().serverLevel())
            );
        });

        ServerTickEvents.END_SERVER_TICK.register(MANAGER::tick);
    }
}
