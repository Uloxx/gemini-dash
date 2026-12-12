package com.blockdash;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
    private int moveCooldown = 0;
    private int wave = 0;
    private int bestWave = 0;

    private static final BlockState[] WALL_COLORS = {
            Blocks.DIAMOND_BLOCK.defaultBlockState(),
            Blocks.GOLD_BLOCK.defaultBlockState(),
            Blocks.EMERALD_BLOCK.defaultBlockState(),
            Blocks.AMETHYST_BLOCK.defaultBlockState(),
            Blocks.LAPIS_BLOCK.defaultBlockState()
    };

    public void startGame(ServerPlayer host, boolean practice, int speedLvl) {
        if (running) stopGame(host.level());

        this.level = host.level();
        this.practiceMode = practice;
        this.speedLevel = speedLvl;
        this.origin = new BlockPos(host.getBlockX() - WIDTH / 2, ARENA_Y, host.getBlockZ() - LENGTH / 2);
        this.running = true;
        this.wave = 0;
        this.spawnCooldown = 30;
        this.moveCooldown = 0;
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
            p.sendSystemMessage(Component.literal("Block Dash basladi!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        }
    }

    public void stopGame(ServerLevel targetLevel) {
        if (!running) return;
        this.running = false;
        for (MovingWall wall : walls) wall.clear(this.level);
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
                            ? Blocks.OBSIDIAN.defaultBlockState()
                            : ((x + z) % 2 == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.QUARTZ_BLOCK.defaultBlockState());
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

            for (UUID uuid : activePlayers) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(uuid);
                if (p != null) {
                    p.sendSystemMessage(
                            Component.literal("Dalga " + wave).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                                    .append(Component.literal(" | Rekor: " + bestWave).withStyle(ChatFormatting.GOLD))
                    );
                }
            }

            int baseDelay = switch (speedLevel) {
                case 1 -> 42;
                case 2 -> 30;
                default -> 55;
            };
            spawnCooldown = Math.max(20, baseDelay - (wave / 3));
        }

        int moveInterval = switch (speedLevel) {
            case 1 -> 4;
            case 2 -> 3;
            default -> 6;
        };
        if (wave > 8) moveInterval = Math.max(2, moveInterval - 1);

        if (--moveCooldown <= 0) {
            moveCooldown = moveInterval;
            Iterator<MovingWall> it = walls.iterator();
            while (it.hasNext()) {
                MovingWall wall = it.next();
                wall.stepForward(level);

                for (UUID uuid : new HashSet<>(activePlayers)) {
                    ServerPlayer p = level.getServer().getPlayerList().getPlayer(uuid);
                    if (p == null) continue;
                    wall.checkCollisionAndPush(p);
                }

                if (wall.z > origin.getZ() + LENGTH) {
                    wall.clear(level);
                    it.remove();
                }
            }
        }

        for (UUID uuid : new HashSet<>(activePlayers)) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(uuid);
            if (p == null) continue;
            if (p.getY() < ARENA_Y - 3) {
                handleFall(p);
            }
        }
    }

    private void handleFall(ServerPlayer p) {
        if (practiceMode) {
            wave = 0;
            for (MovingWall w : walls) w.clear(level);
            walls.clear();
            spawnCooldown = 25;
            p.teleportTo(level, origin.getX() + WIDTH / 2.0, ARENA_Y + 1.2, origin.getZ() + LENGTH - 4.0, Set.of(), 180f, 0f, false);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            p.sendSystemMessage(Component.literal("Dustun! Tekrar dene.").withStyle(ChatFormatting.YELLOW));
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
            case 0 -> {
                for (int x = 0; x < WIDTH; x++) cells.add(new int[]{x, 0});
            }
            case 1 -> {
                int gap = 1 + random.nextInt(WIDTH - 3);
                for (int x = 0; x < WIDTH; x++) {
                    if (x == gap || x == gap + 1) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
            case 2 -> {
                int g1 = 1 + random.nextInt(3);
                int g2 = WIDTH - 2 - random.nextInt(3);
                for (int x = 0; x < WIDTH; x++) {
                    if (x == g1 || x == g2) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
            case 3 -> {
                int jumpSpot = 2 + random.nextInt(WIDTH - 4);
                for (int x = 0; x < WIDTH; x++) {
                    cells.add(new int[]{x, 0});
                    if (x != jumpSpot && x != jumpSpot + 1) {
                        cells.add(new int[]{x, 1});
                        cells.add(new int[]{x, 2});
                    }
                }
            }
            case 4 -> {
                for (int x = 0; x < WIDTH; x++) {
                    if (x % 3 == 1) continue;
                    cells.add(new int[]{x, 0});
                    cells.add(new int[]{x, 1});
                    cells.add(new int[]{x, 2});
                }
            }
            case 5 -> {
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

        MovingWall wall = new MovingWall(origin.getX(), ARENA_Y + 1, origin.getZ(), cells, color);
        wall.place(level);
        walls.add(wall);
    }

    private static class MovingWall {
        final int baseX;
        final int baseY;
        int z;
        final List<int[]> cells;
        final BlockState state;

        MovingWall(int baseX, int baseY, int startZ, List<int[]> cells, BlockState state) {
            this.baseX = baseX;
            this.baseY = baseY;
            this.z = startZ;
            this.cells = cells;
            this.state = state;
        }

        void place(ServerLevel level) {
            for (int[] c : cells) {
                level.setBlockAndUpdate(new BlockPos(baseX + c[0], baseY + c[1], z), state);
            }
        }

        void clear(ServerLevel level) {
            if (level == null) return;
            for (int[] c : cells) {
                level.setBlockAndUpdate(new BlockPos(baseX + c[0], baseY + c[1], z), Blocks.AIR.defaultBlockState());
            }
        }

        void stepForward(ServerLevel level) {
            clear(level);
            z += 1;
            place(level);
        }

        void checkCollisionAndPush(ServerPlayer p) {
            AABB playerBox = p.getBoundingBox().inflate(0.15);
            for (int[] c : cells) {
                int bx = baseX + c[0];
                int by = baseY + c[1];
                AABB blockBox = new AABB(bx, by, z, bx + 1.0, by + 1.0, z + 1.0);
                if (playerBox.intersects(blockBox)) {
                    Vec3 vel = p.getDeltaMovement();
                    p.setDeltaMovement(vel.x * 0.5, Math.max(vel.y, 0.2), Math.max(vel.z, 0.85));
                    p.hurtMarked = true;
                    return;
                }
            }
        }
    }
}
