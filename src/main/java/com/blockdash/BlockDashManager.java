package com.blockdash;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class BlockDashManager {
    private static final int WIDTH = 11;
    private static final int LENGTH = 18;
    private static final int ARENA_Y = 160;

    private boolean running = false;
    private boolean practiceMode = true;
    private int speedLevel = 0;

    private ServerLevel level;
    private BlockPos origin;
    private final List<MovingWall> walls = new ArrayList<>();
    private final Set<UUID> activePlayers = new HashSet<>();
    private final Random random = new Random();

    private int spawnCooldown = 40;
    private int wave = 0;
    private int bestWave = 0;

    private static final BlockState[] WALL_COLORS = {
            Blocks.MAGENTA_CONCRETE.defaultBlockState(),
            Blocks.CYAN_CONCRETE.defaultBlockState(),
            Blocks.LIME_CONCRETE.defaultBlockState(),
            Blocks.ORANGE_CONCRETE.defaultBlockState(),
            Blocks.PURPLE_CONCRETE.defaultBlockState()
    };

    public void startGame(ServerPlayer host, boolean practice, int speedLvl) {
        if (running) stopGame(host.serverLevel());

        this.level = host.serverLevel();
        this.practiceMode = practice;
        this.speedLevel = speedLvl;
        this.origin = new BlockPos(host.getBlockX() - WIDTH / 2, ARENA_Y, host.getBlockZ() - LENGTH / 2);
        this.running = true;
        this.wave = 0;
        this.spawnCooldown = 35;
        this.walls.clear();
        this.activePlayers.clear();

        buildArena(true);

        double spawnX = origin.getX() + WIDTH / 2.0;
        double spawnZ = origin.getZ() + LENGTH - 4.0;

        List<ServerPlayer> targets = practice ? List.of(host) : level.players();
        for (ServerPlayer p : targets) {
            activePlayers.add(p.getUUID());
            p.setGameMode(GameType.ADVENTURE);
            p.teleportTo(level, spawnX, ARENA_Y + 1.2, spawnZ, Set.of(), 180f, 0f, false);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.2f);
        }
    }

    public void stopGame(ServerLevel targetLevel) {
        if (!running) return;
        this.running = false;
        for (MovingWall wall : walls) wall.discard();
        walls.clear();
        if (this.level != null) buildArena(false);
        activePlayers.clear();
    }

    private void buildArena(boolean place) {
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < LENGTH; z++) {
                BlockPos pos = origin.offset(x, 0, z);
                if (!place) {
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                } else {
                    boolean border = (x == 0 || x == WIDTH - 1 || z == 0 || z == LENGTH - 1);
                    BlockState state = border
                            ? Blocks.BLUE_CONCRETE.defaultBlockState()
                            : ((x + z) % 2 == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState());
                    level.setBlockAndUpdate(pos, state);
                }
            }
        }
    }

    public void tick(MinecraftServer server) {
        if (!running || level == null) return;

        if (--spawnCooldown <= 0) {
            wave++;
            if (wave > bestWave) bestWave = wave;
            spawnRandomWall();

            int baseDelay = switch (speedLevel) {
                case 1 -> 42;
                case 2 -> 30;
                default -> 55;
            };
            spawnCooldown = Math.max(20, baseDelay - (wave / 3));
        }

        double baseSpeed = switch (speedLevel) {
            case 1 -> 0.24;
            case 2 -> 0.32;
            default -> 0.17;
        };
        double currentSpeed = Math.min(0.45, baseSpeed + (wave * 0.004));

        Iterator<MovingWall> it = walls.iterator();
        while (it.hasNext()) {
            MovingWall wall = it.next();
            wall.move(currentSpeed);

            for (UUID uuid : new HashSet<>(activePlayers)) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(uuid);
                if (p == null) continue;
                wall.checkCollisionAndPush(p, currentSpeed);
            }

            if (wall.z > origin.getZ() + LENGTH + 1.5) {
                wall.discard();
                it.remove();
            }
        }

        for (UUID uuid : new HashSet<>(activePlayers)) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(uuid);
            if (p == null) continue;

            p.displayClientMessage(
                    Component.literal("Dalga: ").withStyle(ChatFormatting.AQUA)
                            .append(Component.literal(String.valueOf(wave)).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                            .append(Component.literal("  |  Rekor: ").withStyle(ChatFormatting.GRAY))
                            .append(Component.literal(String.valueOf(bestWave)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)),
                    true
            );

            if (p.getY() < ARENA_Y - 3) {
                handleFall(p);
            }
        }
    }

    private void handleFall(ServerPlayer p) {
        if (practiceMode) {
            wave = 0;
            for (MovingWall w : walls) w.discard();
            walls.clear();
            spawnCooldown = 25;
            p.teleportTo(level, origin.getX() + WIDTH / 2.0, ARENA_Y + 1.2, origin.getZ() + LENGTH - 4.0, Set.of(), 180f, 0f, false);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 1.0f, 0.7f);
        } else {
            activePlayers.remove(p.getUUID());
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(level, origin.getX() + WIDTH / 2.0, ARENA_Y + 5.0, origin.getZ() + LENGTH / 2.0, Set.of(), 180f, 25f, false);
            p.sendSystemMessage(Component.literal("Elendin!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));

            if (activePlayers.size() <= 1) {
                if (activePlayers.size() == 1) {
                    ServerPlayer winner = level.getServer().getPlayerList().getPlayer(activePlayers.iterator().next());
                    if (winner != null) {
                        for (ServerPlayer all : level.players()) {
                            all.sendSystemMessage(Component.literal("KAZANAN: " + winner.getName().getString() + "!")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                        }
                    }
                }
                stopGame(level);
            }
        }
    }

    private void spawnRandomWall() {
        BlockState color = WALL_COLORS[random.nextInt(WALL_COLORS.length)];
        int pattern = random.nextInt(6);
        List<int[]> cells = new ArrayList<>();

        switch (pattern) {
            case 0 -> { // Tekli alçak zıplama engeli
                for (int x = 0; x < WIDTH; x++) cells.add(new int[]{x, 0});
            }
            case 1 -> { // 2 blok genişliğinde kapı boşluğu
                int gap = 1 + random.nextInt(WIDTH - 3);
                for (int x = 0; x < WIDTH; x++) {
                    if (x == gap || x == gap + 1) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
            case 2 -> { // İki ayrı dar geçit
                int g1 = 1 + random.nextInt(3);
                int g2 = WIDTH - 2 - random.nextInt(3);
                for (int x = 0; x < WIDTH; x++) {
                    if (x == g1 || x == g2) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
            case 3 -> { // Ortadan atlamalı yüksek duvar
                int jumpSpot = 2 + random.nextInt(WIDTH - 4);
                for (int x = 0; x < WIDTH; x++) {
                    cells.add(new int[]{x, 0});
                    if (x != jumpSpot && x != jumpSpot + 1) {
                        cells.add(new int[]{x, 1});
                        cells.add(new int[]{x, 2});
                    }
                }
            }
            case 4 -> { // Sütunlar (slalom)
                for (int x = 0; x < WIDTH; x++) {
                    if (x % 3 == 1) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
            case 5 -> { // Sağ veya sol açık yarım duvar
                boolean leftOpen = random.nextBoolean();
                for (int x = 0; x < WIDTH; x++) {
                    if (leftOpen && x < 3) continue;
                    if (!leftOpen && x >= WIDTH - 3) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
        }

        walls.add(new MovingWall(level, origin.getX(), ARENA_Y + 1, origin.getZ() - 1.0, cells, color));
    }

    private static class MovingWall {
        final double baseX;
        final double baseY;
        double z;
        final List<int[]> cells;
        final List<Display.BlockDisplay> displays = new ArrayList<>();

        MovingWall(ServerLevel level, double baseX, double baseY, double startZ, List<int[]> cells, BlockState state) {
            this.baseX = baseX;
            this.baseY = baseY;
            this.z = startZ;
            this.cells = cells;

            for (int[] c : cells) {
                Display.BlockDisplay bd = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
                bd.setBlockState(state);
                bd.setPos(baseX + c[0], baseY + c[1], startZ);
                level.addFreshEntity(bd);
                displays.add(bd);
            }
        }

        void move(double dz) {
            this.z += dz;
            for (int i = 0; i < cells.size(); i++) {
                int[] c = cells.get(i);
                displays.get(i).teleportTo(baseX + c[0], baseY + c[1], this.z);
            }
        }

        void checkCollisionAndPush(ServerPlayer p, double speed) {
            AABB playerBox = p.getBoundingBox();
            for (int[] c : cells) {
                double bx = baseX + c[0];
                double by = baseY + c[1];
                AABB blockBox = new AABB(bx, by, this.z, bx + 1.0, by + 1.0, this.z + 1.0);
                if (playerBox.intersects(blockBox)) {
                    Vec3 vel = p.getDeltaMovement();
                    p.setDeltaMovement(vel.x * 0.6, Math.max(vel.y, 0.12), Math.max(vel.z, speed * 1.9 + 0.25));
                    p.hurtMarked = true;
                    return;
                }
            }
        }

        void discard() {
            for (Display.BlockDisplay bd : displays) {
                bd.discard();
            }
            displays.clear();
        }
    }
}
