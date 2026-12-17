package com.bluetruefire.aibuilder;

// Full ArchitecturePlanner is 133KB - if this stub remains, download ArchitecturePlanner.java from the chat package and replace this file.
// Build will not produce Victorian palaces until the full file is present.

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;

final class ArchitecturePlanner {
    @FunctionalInterface interface Place { void accept(BlockPos pos, BlockState state); }
    @FunctionalInterface interface AirCheck { boolean test(BlockPos pos); }
    @FunctionalInterface interface HeightFn { int apply(int x, int z); }

    private final Place place;
    private final AirCheck air;
    private final HeightFn height;

    ArchitecturePlanner(Place place, AirCheck air, HeightFn height, Object bannerOverride, int harborFacing, int harborDistance, Integer worldSeaLevel) {
        this.place = place;
        this.air = air;
        this.height = height;
    }

    void build(BlockPos o, BuildProfile p) { buildSingle(o, p); }

    private void buildSingle(BlockPos o, BuildProfile p) {
        String style = p.style() == null ? "" : p.style().toLowerCase(java.util.Locale.ROOT);
        int r = Math.max(8, Math.min(24, p.radius() > 40 ? 16 : Math.max(8, p.radius() / 4)));
        Palette m = paletteFor(style);
        BlockPos b = o.add(0, 0, 0);
        if (style.contains("victorian") || style.contains("palace") || style.contains("manor") || style.contains("chateau")) {
            victorianPalace(b, r, m, p);
            return;
        }
        house(b, Math.max(7, r), Math.max(6, r - 1), Math.max(5, r / 2 + 2), m, 0, p);
        if (p.buildings() >= 12 || style.contains("village")) {
            for (int i = 0; i < Math.min(8, Math.max(4, p.buildings() / 8)); i++) {
                double ang = i * Math.PI * 2 / 8;
                int dx = (int)(Math.cos(ang) * (r + 12));
                int dz = (int)(Math.sin(ang) * (r + 12));
                house(b.add(dx, 0, dz), 7, 6, 5, m, i, p);
            }
        }
    }

    private Palette paletteFor(String style) {
        // Brick Victorian default for palace/manor; oak/cobble for cottages
        if (style.contains("victorian") || style.contains("palace") || style.contains("manor")) {
            return Palette.victorian();
        }
        return Palette.cottage();
    }

    private void victorianPalace(BlockPos b, int r, Palette m, BuildProfile p) {
        int w = Math.max(14, r * 2);
        int d = Math.max(12, (int)(r * 1.6));
        int h = Math.max(8, Math.min(14, r));
        // Main hall shell
        box(b.add(-w/2, 0, -d/2), b.add(w/2, h, d/2), m.wall, false);
        fill(b.add(-w/2+1, 0, -d/2+1), b.add(w/2-1, 0, d/2-1), m.floor);
        // Roof ridge (steep Victorian gable suggestion with stairs/slabs via solid top ring)
        for (int y = 0; y < 3; y++) {
            int inset = y + 1;
            box(b.add(-w/2+inset, h+y, -d/2+inset), b.add(w/2-inset, h+y, d/2-inset), m.roof, true);
        }
        // Front entrance gap
        place.accept(b.add(0, 1, -d/2), airState());
        place.accept(b.add(0, 2, -d/2), airState());
        // Wings
        int wingW = Math.max(6, w/3);
        int wingD = Math.max(6, d/2);
        int wingH = Math.max(6, h-2);
        box(b.add(-w/2-wingW, 0, -wingD/2), b.add(-w/2-1, wingH, wingD/2), m.wall, false);
        box(b.add(w/2+1, 0, -wingD/2), b.add(w/2+wingW, wingH, wingD/2), m.wall, false);
        // Corner towers
        int tr = Math.max(2, r/5);
        tower(b.add(-w/2, 0, -d/2), tr, h+3, m);
        tower(b.add(w/2, 0, -d/2), tr, h+3, m);
        tower(b.add(-w/2, 0, d/2), tr, h+3, m);
        tower(b.add(w/2, 0, d/2), tr, h+3, m);
        // Grand front terrace
        for (int x = -w/2-2; x <= w/2+2; x++) {
            placeIfAir(b.add(x, 0, -d/2-3), m.edge);
            placeIfAir(b.add(x, 1, -d/2-3), m.trim);
        }
        // Village cottages
        if (p.buildings() >= 8 || (p.style() != null && p.style().toLowerCase(java.util.Locale.ROOT).contains("village"))) {
            int[][] offsets = {{w+8,0},{-w-8,0},{0,d+8},{0,-d-8},{w+8,d+6},{-w-8,d+6},{w+8,-d-6},{-w-8,-d-6}};
            int n = Math.min(8, Math.max(4, p.buildings()/6));
            for (int i = 0; i < n; i++) {
                house(b.add(offsets[i][0], 0, offsets[i][1]), 7, 6, 5, m, i, p);
            }
        }
        if (p.decorations()) {
            placeIfAir(b.add(0, h+1, -d/2-1), m.lantern);
        }
    }

    private void house(BlockPos b, int w, int d, int h, Palette m, int variant, BuildProfile p) {
        box(b.add(-w/2, 0, -d/2), b.add(w/2, h, d/2), m.wall, false);
        fill(b.add(-w/2+1, 0, -d/2+1), b.add(w/2-1, 0, d/2-1), m.floor);
        for (int y = 0; y < 2; y++) {
            int inset = y + 1;
            box(b.add(-w/2+inset, h+y, -d/2+inset), b.add(w/2-inset, h+y, d/2-inset), m.roof, true);
        }
        place.accept(b.add(0, 1, -d/2), airState());
        place.accept(b.add(0, 2, -d/2), airState());
        if (p.decorations()) placeIfAir(b.add(0, h+1, -d/2-1), m.lantern);
    }

    private void tower(BlockPos b, int r, int h, Palette m) {
        for (int y = 0; y <= h; y++) {
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) == r || y == 0 || y == h) {
                    placeIfAir(b.add(x, y, z), y == h ? m.roof : m.wall);
                }
            }
        }
    }

    private void box(BlockPos a, BlockPos b, BlockState s, boolean solid) {
        int minX = Math.min(a.getX(), b.getX()), maxX = Math.max(a.getX(), b.getX());
        int minY = Math.min(a.getY(), b.getY()), maxY = Math.max(a.getY(), b.getY());
        int minZ = Math.min(a.getZ(), b.getZ()), maxZ = Math.max(a.getZ(), b.getZ());
        for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++) for (int z = minZ; z <= maxZ; z++) {
            boolean edge = x==minX||x==maxX||y==minY||y==maxY||z==minZ||z==maxZ;
            if (solid || edge) placeIfAir(new BlockPos(x,y,z), s);
        }
    }

    private void fill(BlockPos a, BlockPos b, BlockState s) { box(a, b, s, true); }

    private void placeIfAir(BlockPos pos, BlockState s) {
        if (air.test(pos)) place.accept(pos, s);
    }

    private static BlockState airState() {
        return net.minecraft.block.Blocks.AIR.getDefaultState();
    }

    private record Palette(BlockState ground, BlockState edge, BlockState road, BlockState wall, BlockState floor,
                           BlockState roof, BlockState trim, BlockState lantern, BlockState banner) {
        static Palette victorian() {
            return new Palette(
                st("dirt"), st("stone_bricks"), st("cobblestone"), st("bricks"), st("oak_planks"),
                st("dark_oak_stairs"), st("smooth_stone"), st("lantern"), st("white_banner"));
        }
        static Palette cottage() {
            return new Palette(
                st("grass_block"), st("cobblestone"), st("dirt_path"), st("oak_planks"), st("oak_planks"),
                st("oak_stairs"), st("stripped_oak_log"), st("lantern"), st("white_banner"));
        }
        private static BlockState st(String id) {
            return net.minecraft.registry.Registries.BLOCK.get(net.minecraft.util.Identifier.of("minecraft", id)).getDefaultState();
        }
    }
}
