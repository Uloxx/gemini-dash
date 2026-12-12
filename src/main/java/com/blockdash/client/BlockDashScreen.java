package com.blockdash.client;

import com.blockdash.BlockDashMod;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class BlockDashScreen extends Screen {
    private boolean practiceMode = true;
    private int speedLevel = 0;

    public BlockDashScreen() {
        super(Component.literal("BLOCK DASH").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;

        this.addRenderableWidget(Button.builder(getModeLabel(), btn -> {
            practiceMode = !practiceMode;
            btn.setMessage(getModeLabel());
        }).bounds(cx - 105, cy - 42, 210, 22).build());

        this.addRenderableWidget(Button.builder(getSpeedLabel(), btn -> {
            speedLevel = (speedLevel + 1) % 3;
            btn.setMessage(getSpeedLabel());
        }).bounds(cx - 105, cy - 14, 210, 22).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("OYUNU BASLAT").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                btn -> {
                    ClientPlayNetworking.send(new BlockDashMod.StartPayload(practiceMode, speedLevel));
                    this.onClose();
                }
        ).bounds(cx - 105, cy + 18, 210, 24).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("Durdur ve Arenayi Temizle").withStyle(ChatFormatting.RED),
                btn -> {
                    ClientPlayNetworking.send(new BlockDashMod.StopPayload());
                    this.onClose();
                }
        ).bounds(cx - 105, cy + 48, 210, 20).build());
    }

    private Component getModeLabel() {
        return Component.literal("Mod: ")
                .append(practiceMode
                        ? Component.literal("Practice (Tek Kisilik)").withStyle(ChatFormatting.AQUA)
                        : Component.literal("Cok Oyunculu (Eleme)").withStyle(ChatFormatting.GOLD));
    }

    private Component getSpeedLabel() {
        Component val = switch (speedLevel) {
            case 1 -> Component.literal("Hizli").withStyle(ChatFormatting.YELLOW);
            case 2 -> Component.literal("Kaos").withStyle(ChatFormatting.RED);
            default -> Component.literal("Normal").withStyle(ChatFormatting.GREEN);
        };
        return Component.literal("Hiz: ").append(val);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
