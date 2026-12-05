/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.World
 */
package net.redeorbit.admin;

import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

final class LobbyBuilder {
    private final World w;
    private final int ground;
    private final Random random = new Random(82417L);

    private LobbyBuilder(World world, int n) {
        this.w = world;
        this.ground = n;
    }

    static Location build(World world) {
        int n = Math.max(world.getMinHeight() + 24, 80);
        LobbyBuilder lobbyBuilder = new LobbyBuilder(world, n);
        lobbyBuilder.clearArea();
        lobbyBuilder.island();
        lobbyBuilder.plaza();
        lobbyBuilder.fountain();
        lobbyBuilder.portal();
        lobbyBuilder.houses();
        lobbyBuilder.market();
        lobbyBuilder.lamps();
        lobbyBuilder.trees();
        lobbyBuilder.parkour();
        Location location = new Location(world, 0.5, (double)(n + 1), 7.5, 180.0f, 0.0f);
        world.setSpawnLocation(location);
        return location;
    }

    private void put(int n, int n2, int n3, Material material) {
        this.w.getBlockAt(n, n2, n3).setType(material, false);
    }

    private void put(int n, int n2, Material material) {
        this.put(n, this.ground, n2, material);
    }

    private void fill(int n, int n2, int n3, int n4, int n5, int n6, Material material) {
        for (int i = Math.min(n, n4); i <= Math.max(n, n4); ++i) {
            for (int j = Math.min(n2, n5); j <= Math.max(n2, n5); ++j) {
                for (int k = Math.min(n3, n6); k <= Math.max(n3, n6); ++k) {
                    this.put(i, j, k, material);
                }
            }
        }
    }

    private void clearArea() {
        for (int i = -58; i <= 58; ++i) {
            for (int j = -58; j <= 58; ++j) {
                if (i * i + j * j > 3364) continue;
                for (int k = this.ground + 1; k <= this.ground + 28; ++k) {
                    this.put(i, k, j, Material.AIR);
                }
            }
        }
    }

    private void island() {
        int n;
        int n2;
        int n3;
        for (n3 = -57; n3 <= 57; ++n3) {
            for (int i = -57; i <= 57; ++i) {
                double d = Math.sqrt(n3 * n3 + i * i);
                if (d > 57.0) continue;
                this.put(n3, this.ground - 1, i, d < 53.0 ? Material.GRASS_BLOCK : Material.MOSS_BLOCK);
                this.put(n3, this.ground - 2, i, Material.DIRT);
                this.put(n3, this.ground - 3, i, Material.DIRT);
                n2 = 4 + (int)Math.max(0.0, (d - 19.0) / 2.2);
                for (n = 4; n <= n2; ++n) {
                    this.put(n3, this.ground - n, i, n > 12 ? Material.DEEPSLATE : Material.STONE);
                }
            }
        }
        for (n3 = 0; n3 < 16; ++n3) {
            double d = Math.PI * 2 * (double)n3 / 16.0;
            int n4 = (int)(Math.cos(d) * 38.0);
            n2 = (int)(Math.sin(d) * 38.0);
            n = 5 + this.random.nextInt(7);
            for (int i = 1; i <= n; ++i) {
                for (int j = -Math.max(0, 2 - i / 3); j <= Math.max(0, 2 - i / 3); ++j) {
                    for (int k = -Math.max(0, 2 - i / 3); k <= Math.max(0, 2 - i / 3); ++k) {
                        this.put(n4 + j, this.ground - 8 - i, n2 + k, Material.STONE);
                    }
                }
            }
        }
    }

    private void plaza() {
        int n;
        int n2;
        int n3;
        for (n3 = -30; n3 <= 30; ++n3) {
            for (n2 = -30; n2 <= 30; ++n2) {
                n = Math.max(Math.abs(n3), Math.abs(n2));
                Material material = Material.STONE_BRICKS;
                int n4 = Math.floorMod(n3 * 7 + n2 * 11, 19);
                if (n4 == 0) {
                    material = Material.MOSSY_STONE_BRICKS;
                } else if (n4 == 1) {
                    material = Material.COBBLESTONE;
                } else if (n4 == 2) {
                    material = Material.POLISHED_ANDESITE;
                }
                if (n >= 28) {
                    Material material2 = n == 30 ? Material.DEEPSLATE_BRICKS : (material = n == 29 ? Material.POLISHED_ANDESITE : Material.STONE_BRICKS);
                }
                if (Math.abs(n3) <= 2 || Math.abs(n2) <= 2) {
                    material = (Math.floorDiv(n3, 3) + Math.floorDiv(n2, 3)) % 2 == 0 ? Material.POLISHED_ANDESITE : Material.STONE_BRICKS;
                }
                this.put(n3, n2, material);
            }
        }
        for (n3 = -1; n3 <= 1; n3 += 2) {
            for (n2 = -10; n2 <= 10; ++n2) {
                this.put(n3 * 4, this.ground, n2, Material.DEEPSLATE_TILES);
                this.put(n2, this.ground, n3 * 4, Material.DEEPSLATE_TILES);
                if (Math.floorMod(n2, 4) != 0) continue;
                this.put(n3 * 5, this.ground, n2, Material.MOSSY_STONE_BRICKS);
                this.put(n2, this.ground, n3 * 5, Material.MOSSY_STONE_BRICKS);
            }
        }
        for (n3 = -30; n3 <= 30; ++n3) {
            for (n2 = -30; n2 <= 30; ++n2) {
                if (Math.max(Math.abs(n3), Math.abs(n2)) != 30) continue;
                this.put(n3, this.ground + 1, n2, Material.STONE_BRICK_WALL);
                if ((n3 + n2) % 4 != 0) continue;
                this.put(n3, this.ground + 2, n2, Material.LANTERN);
            }
        }
        for (n3 = -3; n3 <= 3; ++n3) {
            for (n2 = 0; n2 < 4; ++n2) {
                int n5 = n2 == 0 ? n3 : (n2 == 1 ? n3 : (n = n2 == 2 ? -32 : 32));
                int n6 = n2 == 0 ? -32 : (n2 == 1 ? 32 : (n2 == 2 ? n3 : n3));
                this.put(n, this.ground, n6, Material.STONE_BRICKS);
                this.put(n, this.ground - 1, n6, Material.COBBLED_DEEPSLATE);
            }
        }
        for (n3 = 9; n3 <= 10; ++n3) {
            for (n2 = -n3; n2 <= n3; ++n2) {
                for (n = -n3; n <= n3; ++n) {
                    if (n2 * n2 + n * n < n3 * n3 - 2 || n2 * n2 + n * n > n3 * n3 + 2) continue;
                    this.put(n2, n, Material.POLISHED_ANDESITE);
                }
            }
        }
    }

    private void fountain() {
        int n;
        int n2;
        for (n2 = -6; n2 <= 6; ++n2) {
            for (n = -6; n <= 6; ++n) {
                if (n2 * n2 + n * n > 36) continue;
                this.put(n2, this.ground, n, Material.STONE_BRICKS);
                if (n2 * n2 + n * n > 16) continue;
                this.put(n2, this.ground, n, Material.WATER);
            }
        }
        for (n2 = 5; n2 <= 6; ++n2) {
            for (n = -n2; n <= n2; ++n) {
                for (int i = -n2; i <= n2; ++i) {
                    if (n * n + i * i < n2 * n2 - 2 || n * n + i * i > n2 * n2 + 2) continue;
                    this.put(n, this.ground + 1, i, Material.STONE_BRICK_WALL);
                }
            }
        }
        this.fill(-1, this.ground + 1, -1, 1, this.ground + 3, 1, Material.POLISHED_DIORITE);
        this.put(0, this.ground + 4, 0, Material.WATER);
        this.put(0, this.ground + 3, 0, Material.WATER);
        for (int[] nArray : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            this.put(nArray[0], this.ground + 1, nArray[1], Material.CHISELED_STONE_BRICKS);
            this.put(nArray[0], this.ground + 2, nArray[1], Material.WALL_TORCH);
        }
        for (int[] nArray : new int[][]{{-8, 0}, {8, 0}, {0, -8}, {0, 8}}) {
            this.put(nArray[0], this.ground + 1, nArray[1], Material.LANTERN);
        }
    }

    private void portal() {
        int n;
        int n2 = -25;
        this.fill(-1, this.ground + 1, n2 - 1, 1, this.ground + 10, n2 + 1, Material.CRYING_OBSIDIAN);
        this.fill(-2, this.ground + 1, n2, -2, this.ground + 9, n2, Material.PURPUR_PILLAR);
        this.fill(2, this.ground + 1, n2, 2, this.ground + 9, n2, Material.PURPUR_PILLAR);
        this.fill(-3, this.ground + 9, n2, 3, this.ground + 10, n2, Material.DEEPSLATE_BRICKS);
        this.fill(-1, this.ground + 2, n2, 1, this.ground + 8, n2, Material.PURPLE_STAINED_GLASS);
        for (n = this.ground + 2; n <= this.ground + 8; ++n) {
            this.put(-4, n, n2, Material.AMETHYST_BLOCK);
            this.put(4, n, n2, Material.AMETHYST_BLOCK);
            this.put(-5, n, n2, Material.PURPUR_BLOCK);
            this.put(5, n, n2, Material.PURPUR_BLOCK);
        }
        for (n = -6; n <= 6; ++n) {
            this.put(n, this.ground, n2, Material.POLISHED_BLACKSTONE_BRICKS);
            this.put(n, this.ground + 1, n2, Material.PURPUR_BLOCK);
        }
        for (n = -2; n <= 2; ++n) {
            for (int i = this.ground + 11; i <= this.ground + 14; ++i) {
                if (Math.abs(n) + i - this.ground - 11 >= 4) continue;
                this.put(n, i, n2, Material.AMETHYST_CLUSTER);
            }
        }
        for (int n3 : new int[]{-1, 1}) {
            this.fill(n3 * 7, this.ground + 1, n2 - 2, n3 * 7, this.ground + 6, n2 + 2, Material.POLISHED_BLACKSTONE_BRICKS);
            this.put(n3 * 7, this.ground + 7, n2, Material.LANTERN);
            for (int i = 0; i < 4; ++i) {
                this.put(n3 * (8 + i), this.ground + 5 - i, n2, Material.AMETHYST_BLOCK);
            }
        }
    }

    private void houses() {
        this.house(-21, -21, 15, 15, true);
        this.house(21, -21, 15, 15, false);
        this.house(-21, 21, 15, 15, false);
        this.house(21, 21, 15, 15, true);
    }

    /*
     * WARNING - void declaration
     */
    private void house(int n, int n2, int n3, int n4, boolean bl) {
        int n5;
        int n6;
        int n7;
        int n8;
        int[] nArray;
        int n92;
        void var10_15;
        void var10_13;
        int n10;
        void object;
        int n11 = n - n3 / 2;
        int n12 = n + n3 / 2;
        int n13 = n2 - n4 / 2;
        int n14 = n2 + n4 / 2;
        this.fill(n11, this.ground + 1, n13, n12, this.ground + 2, n14, Material.COBBLED_DEEPSLATE);
        this.fill(n11 + 1, this.ground + 3, n13 + 1, n12 - 1, this.ground + 8, n14 - 1, Material.SPRUCE_PLANKS);
        int n102 = n11;
        while (object <= n12) {
            for (n10 = this.ground + 3; n10 <= this.ground + 9; ++n10) {
                this.put((int)object, n10, n13, Material.DARK_OAK_LOG);
                this.put((int)object, n10, n14, Material.DARK_OAK_LOG);
            }
            ++object;
        }
        int n15 = n13;
        while (var10_13 <= n14) {
            for (n10 = this.ground + 3; n10 <= this.ground + 9; ++n10) {
                this.put(n11, n10, (int)var10_13, Material.DARK_OAK_LOG);
                this.put(n12, n10, (int)var10_13, Material.DARK_OAK_LOG);
            }
            ++var10_13;
        }
        int n16 = this.ground + 4;
        while (var10_15 <= this.ground + 7) {
            for (n10 = n11 + 2; n10 <= n12 - 2; ++n10) {
                this.put(n10, (int)var10_15, n13, Material.SPRUCE_PLANKS);
                this.put(n10, (int)var10_15, n14, Material.SPRUCE_PLANKS);
            }
            ++var10_15;
        }
        for (int n92 : new int[]{n - 4, n, n + 4}) {
            nArray = new int[]{n2 - 4, n2 + 4};
            n8 = nArray.length;
            for (n7 = 0; n7 < n8; ++n7) {
                n6 = nArray[n7];
                this.fill(n92, this.ground + 3, n6, n92, this.ground + 9, n6, Material.DARK_OAK_LOG);
            }
        }
        for (int n92 : new int[]{-1, 1}) {
            nArray = new int[]{n - 3, n + 3};
            n8 = nArray.length;
            for (n7 = 0; n7 < n8; ++n7) {
                n6 = nArray[n7];
                this.put(n6, this.ground + 5, n2 + n92 * 7, Material.YELLOW_STAINED_GLASS);
                this.put(n6, this.ground + 6, n2 + n92 * 7, Material.YELLOW_STAINED_GLASS);
                this.put(n6, this.ground + 5, n2 + n92 * 8, Material.SPRUCE_TRAPDOOR);
            }
        }
        int[] nArray2 = new int[]{n2 - 3, n2 + 3};
        n10 = nArray2.length;
        for (n5 = 0; n5 < n10; ++n5) {
            n92 = nArray2[n5];
            this.put(n - 7, this.ground + 5, n92, Material.YELLOW_STAINED_GLASS);
            this.put(n + 7, this.ground + 5, n92, Material.YELLOW_STAINED_GLASS);
        }
        Material material = bl ? Material.PURPLE_TERRACOTTA : Material.RED_TERRACOTTA;
        for (n10 = 0; n10 < 5; ++n10) {
            int n17;
            n5 = this.ground + 10 + n10;
            n92 = n10;
            for (n17 = n11 - n92; n17 <= n12 + n92; ++n17) {
                for (n8 = n13 - n92; n8 <= n14 + n92; ++n8) {
                    if (n17 != n11 - n92 && n17 != n12 + n92 && n8 != n13 - n92 && n8 != n14 + n92 && n10 != 4) continue;
                    this.put(n17, n5, n8, material);
                }
            }
            for (n17 = n11 - n92; n17 <= n12 + n92; ++n17) {
                this.put(n17, n5, n13 - n92, Material.DARK_OAK_PLANKS);
                this.put(n17, n5, n14 + n92, Material.DARK_OAK_PLANKS);
            }
        }
        this.fill(n - 1, this.ground + 14, n2 - 1, n + 1, this.ground + 15, n2 + 1, Material.DARK_OAK_LOG);
        n10 = n2 < 0 ? 1 : -1;
        this.fill(n - 1, this.ground + 3, n2 + n10 * 7, n + 1, this.ground + 5, n2 + n10 * 7, Material.AIR);
        this.put(n - 2, this.ground + 5, n2 + n10 * 7, Material.LANTERN);
        this.put(n + 2, this.ground + 5, n2 + n10 * 7, Material.LANTERN);
        for (n5 = 1; n5 <= 6; ++n5) {
            this.put(n, this.ground, n2 + n10 * (7 + n5), Material.COBBLESTONE);
            if (n5 >= 4) continue;
            this.put(n, this.ground + 1, n2 + n10 * (7 + n5), Material.STONE_BRICKS);
        }
        this.fill(n - 1, this.ground + 1, n2 - 1, n + 1, this.ground + 2, n2 + 1, Material.SPRUCE_PLANKS);
    }

    private void market() {
        this.booth(-13, 0, Material.PURPLE_WOOL);
        this.booth(13, 0, Material.MAGENTA_WOOL);
        this.booth(0, 14, Material.WHITE_WOOL);
        for (int[] nArray : new int[][]{{-13, 0}, {13, 0}, {0, 14}}) {
            this.fill(nArray[0] - 2, this.ground + 1, nArray[1] - 2, nArray[0] + 2, this.ground + 1, nArray[1] + 2, Material.SPRUCE_PLANKS);
            for (int n : new int[]{-2, 2}) {
                for (int n2 : new int[]{-2, 2}) {
                    this.fill(nArray[0] + n, this.ground + 2, nArray[1] + n2, nArray[0] + n, this.ground + 5, nArray[1] + n2, Material.STRIPPED_SPRUCE_LOG);
                }
            }
        }
    }

    private void booth(int n, int n2, Material material) {
        for (int i = -3; i <= 3; ++i) {
            for (int j = -3; j <= 3; ++j) {
                if (Math.abs(i) != 3 && Math.abs(j) != 3) continue;
                this.put(n + i, this.ground + 6, n2 + j, material);
            }
        }
        for (int n3 : new int[]{-3, 3}) {
            for (int n4 : new int[]{-3, 3}) {
                this.fill(n + n3, this.ground + 2, n2 + n4, n + n3, this.ground + 5, n2 + n4, Material.SPRUCE_FENCE);
            }
        }
        this.fill(n - 2, this.ground + 2, n2 - 1, n + 2, this.ground + 2, n2 + 1, Material.BARREL);
        this.put(n, this.ground + 3, n2, Material.FLOWER_POT);
        this.put(n - 2, this.ground + 3, n2 - 2, Material.LANTERN);
    }

    private void lamps() {
        for (int[] nArray : new int[][]{{-17, -12}, {17, -12}, {-17, 12}, {17, 12}, {-11, -17}, {11, -17}, {-11, 17}, {11, 17}, {-27, 0}, {27, 0}, {0, -28}, {0, 28}}) {
            this.fill(nArray[0], this.ground + 1, nArray[1], nArray[0], this.ground + 4, nArray[1], Material.SPRUCE_FENCE);
            this.put(nArray[0], this.ground + 5, nArray[1], Material.IRON_BARS);
            this.put(nArray[0], this.ground + 6, nArray[1], Material.LANTERN);
            this.put(nArray[0] - 1, this.ground + 4, nArray[1], Material.SPRUCE_FENCE);
            this.put(nArray[0] + 1, this.ground + 4, nArray[1], Material.SPRUCE_FENCE);
        }
    }

    private void trees() {
        int n;
        int n2;
        int n3;
        double d;
        int n4;
        for (n4 = 0; n4 < 48; ++n4) {
            d = Math.PI * 2 * (double)n4 / 48.0;
            n3 = 37 + this.random.nextInt(10);
            n2 = (int)Math.round(Math.cos(d) * (double)n3);
            n = (int)Math.round(Math.sin(d) * (double)n3);
            this.tree(n2, n, 5 + this.random.nextInt(4));
        }
        for (n4 = 0; n4 < 90; ++n4) {
            d = this.random.nextDouble() * Math.PI * 2.0;
            n3 = 34 + this.random.nextInt(12);
            n2 = (int)(Math.cos(d) * (double)n3);
            n = (int)(Math.sin(d) * (double)n3);
            Material material = (new Material[]{Material.FERN, Material.SHORT_GRASS, Material.AZURE_BLUET, Material.ALLIUM, Material.LILAC})[this.random.nextInt(5)];
            this.put(n2, this.ground + 1, n, material);
        }
    }

    private void tree(int n, int n2, int n3) {
        int n4;
        for (n4 = 1; n4 <= n3; ++n4) {
            this.put(n, this.ground + n4, n2, Material.DARK_OAK_LOG);
        }
        for (n4 = -2; n4 <= 2; ++n4) {
            for (int i = -3; i <= 3; ++i) {
                for (int j = -3; j <= 3; ++j) {
                    int n5 = i * i + j * j + Math.abs(n4) * 2;
                    if (n5 > 12 || Math.abs(i) == 3 && Math.abs(j) == 3) continue;
                    this.put(n + i, this.ground + n3 + n4, n2 + j, Material.OAK_LEAVES);
                }
            }
        }
        this.put(n, this.ground + n3 + 3, n2, Material.OAK_LEAVES);
    }

    private void parkour() {
        int[][] nArrayArray;
        for (int[] nArray : nArrayArray = new int[][]{{17, 18, 2}, {20, 21, 3}, {24, 23, 4}, {28, 22, 5}, {31, 18, 6}, {30, 13, 7}, {26, 10, 8}, {21, 8, 9}}) {
            int n = this.ground + nArray[2];
            for (int i = -1; i <= 1; ++i) {
                for (int j = -1; j <= 1; ++j) {
                    this.put(nArray[0] + i, n, nArray[1] + j, i == 0 && j == 0 ? Material.AMETHYST_BLOCK : Material.PURPUR_BLOCK);
                }
            }
            this.put(nArray[0], n + 1, nArray[1], Material.AMETHYST_CLUSTER);
        }
        for (int i = 15; i <= 19; ++i) {
            this.put(i, this.ground, 20, Material.PURPUR_BLOCK);
            this.put(i, this.ground + 1, 20, Material.IRON_BARS);
        }
    }
}

