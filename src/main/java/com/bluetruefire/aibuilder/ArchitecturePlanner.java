package com.bluetruefire.aibuilder;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;
import java.util.Random;

/**
 * BABT 0.9.30-galore ArchitecturePlanner.
 * Layered style routing: Victorian palace/village, civilization districts,
 * civic institutions, industry, organic landscaping, and micro-details.
 * Brigadier commands are owned by AIWorldBuilder and remain unchanged.
 */
final class ArchitecturePlanner {
    @FunctionalInterface interface Place { void accept(BlockPos pos, BlockState state); }
    @FunctionalInterface interface AirCheck { boolean test(BlockPos pos); }
    @FunctionalInterface interface HeightFn { int apply(int x, int z); }

    private final Place place;
    private final AirCheck air;
    private final HeightFn height;
    private final Object bannerOverride;
    private final Random rng = new Random(0xBABT30L);

    ArchitecturePlanner(Place place, AirCheck air, HeightFn height, Object bannerOverride,
                        int harborFacing, int harborDistance, Integer worldSeaLevel) {
        this.place = place;
        this.air = air;
        this.height = height;
        this.bannerOverride = bannerOverride;
    }

    void build(BlockPos o, BuildProfile p) { buildSingle(o, p); }

    private void buildSingle(BlockPos o, BuildProfile p) {
        String style = p.style() == null ? "" : p.style().toLowerCase(Locale.ROOT);
        int r = Math.max(12, Math.min(48, p.radius() > 80 ? 28 : Math.max(12, p.radius() / 3)));
        Palette m = paletteFor(style);
        int y = o.getY();

        if (p.roads() || p.largeArchitecture() || r >= 20) {
            ringRoad(o, r, m, y);
        }

        boolean civ = p.largeArchitecture() || r >= 28 || p.buildings() >= 60
                || style.contains("civilization") || style.contains("kingdom") || style.contains("empire");
        boolean victorian = style.contains("victorian") || style.contains("palace")
                || style.contains("manor") || style.contains("chateau");

        if (civ) {
            civilizationLayout(o, r, m, p, y);
        } else if (victorian) {
            victorianPalace(o, Math.max(10, Math.min(20, r)), m, p);
        } else if (style.contains("fortress") || style.contains("castle") || style.contains("citadel")) {
            fortress(o, r, m, p);
        } else if (style.contains("cottage") || style.contains("village") || style.contains("hamlet")) {
            village(o, r, m, p);
        } else {
            house(o, Math.max(7, r / 2), Math.max(6, r / 2 - 1), Math.max(5, 4 + r / 6), m, 0, p);
            if (p.buildings() >= 10 || style.contains("town")) {
                scatterHomes(o, r, m, p, Math.min(12, Math.max(4, p.buildings() / 8)));
            }
        }

        if (r >= 14) {
            foundationSkirt(o, r, m, y);
            if (p.landscaping()) {
                landscapingRing(o, r, m, y);
            }
        }
    }

    private void victorianPalace(BlockPos b, int r, Palette m, BuildProfile p) {
        int w = Math.max(16, r * 2);
        int d = Math.max(12, (int) (r * 1.7));
        int h = Math.max(9, Math.min(14, r));

        shell(b, w, d, h, m);
        pitchedRoof(b, w, d, h, m);
        cornerQuoins(b, w, d, h, m);
        entranceStoop(b, d, m);
        windowsFront(b, w, d, h, m);
        int ww = Math.max(6, w / 3), wd = Math.max(6, d / 2), wh = Math.max(6, h - 2);
        shell(b.add(-(w / 2 + ww / 2 + 1), 0, 0), ww, wd, wh, m);
        shell(b.add(w / 2 + ww / 2 + 1, 0, 0), ww, wd, wh, m);
        pitchedRoof(b.add(-(w / 2 + ww / 2 + 1), 0, 0), ww, wd, wh, m);
        pitchedRoof(b.add(w / 2 + ww / 2 + 1, 0, 0), ww, wd, wh, m);
        int tr = Math.max(2, r / 5), th = h + 4;
        tower(b.add(-w / 2, 0, -d / 2), tr, th, m);
        tower(b.add(w / 2, 0, -d / 2), tr, th, m);
        tower(b.add(-w / 2, 0, d / 2), tr, th, m);
        tower(b.add(w / 2, 0, d / 2), tr, th, m);
        for (int x = -w / 2 - 2; x <= w / 2 + 2; x++) {
            placeIfAir(b.add(x, 0, -d / 2 - 3), m.edge);
            placeIfAir(b.add(x, 1, -d / 2 - 3), m.trim);
        }
        if (p.decorations()) {
            placeIfAir(b.add(0, h + 1, -d / 2 - 1), m.lantern);
            placeIfAir(b.add(-w / 2 - 1, 2, -d / 2 - 1), m.banner);
            placeIfAir(b.add(w / 2 + 1, 2, -d / 2 - 1), m.banner);
        }
        if (p.buildings() >= 6 || (p.style() != null && p.style().toLowerCase(Locale.ROOT).contains("village"))) {
            int n = Math.min(10, Math.max(4, p.buildings() / 5));
            for (int i = 0; i < n; i++) {
                double ang = i * Math.PI * 2 / n;
                int dx = (int) (Math.cos(ang) * (w / 2 + 14));
                int dz = (int) (Math.sin(ang) * (d / 2 + 14));
                house(b.add(dx, 0, dz), 7, 6, 5, m, i, p);
            }
        }
    }

    private void civilizationLayout(BlockPos o, int r, Palette m, BuildProfile p, int y) {
        plaza(o, Math.max(6, r / 5), m);
        civicCampus(o.add(0, 0, -r / 2), Math.max(8, r / 4), m, p);
        marketDistrict(o.add(r / 2, 0, 0), Math.max(6, r / 5), m, p);
        residentialCluster(o.add(0, 0, r / 2), Math.max(8, r / 3), m, p);
        industryYard(o.add(-r / 2, 0, 0), Math.max(6, r / 5), m, p);
        for (int i = -r + 2; i <= r - 2; i++) {
            terrainPlace(o, i, 0, m.road, y);
            terrainPlace(o, 0, i, m.road, y);
        }
        for (int[] g : new int[][]{{0, -r + 1}, {0, r - 1}, {-r + 1, 0}, {r - 1, 0}}) {
            gatehouse(o.add(g[0], 0, g[1]), m);
        }
        for (int i = -r + 6; i <= r - 6; i += 6) {
            streetLamp(o.add(i, 0, 2), m);
            streetLamp(o.add(2, 0, i), m);
        }
    }

    private void civicCampus(BlockPos c, int r, Palette m, BuildProfile p) {
        grandLibrary(c, Math.max(8, r), m);
        courthouse(c.add(r + 6, 0, 0), Math.max(7, r - 1), m);
        clockTower(c.add(-r - 4, 0, 0), m);
        if (p.decorations()) monument(c.add(0, 0, r / 2 + 3), m);
    }

    private void marketDistrict(BlockPos c, int r, Palette m, BuildProfile p) {
        plaza(c, Math.max(4, r / 2), m);
        for (int i = -2; i <= 2; i++) {
            marketStall(c.add(i * 4, 0, -r / 2), m, i);
            marketStall(c.add(i * 4, 0, r / 2), m, i + 3);
        }
        guildhall(c.add(0, 0, 0), Math.max(8, r), m);
    }

    private void residentialCluster(BlockPos c, int r, Palette m, BuildProfile p) {
        int n = Math.min(16, Math.max(6, p.buildings() / 6));
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n;
            int dx = (int) (Math.cos(ang) * (r * 0.7));
            int dz = (int) (Math.sin(ang) * (r * 0.7));
            house(c.add(dx, 0, dz), 7, 6, 5, m, i, p);
        }
    }

    private void industryYard(BlockPos c, int r, Palette m, BuildProfile p) {
        windmill(c, m);
        for (int i = 0; i < 4; i++) {
            placeIfAir(c.add(3 + i, 0, 3), m.edge);
            placeIfAir(c.add(3 + i, 0, 4), state("hay_block"));
        }
        waterTower(c.add(-5, 0, 3), m);
    }

    private void village(BlockPos o, int r, Palette m, BuildProfile p) {
        plaza(o, 5, m);
        int n = Math.min(14, Math.max(5, p.buildings() / 5));
        scatterHomes(o, r, m, p, n);
        marketStall(o.add(3, 0, 3), m, 0);
        marketStall(o.add(-3, 0, 3), m, 1);
        if (p.decorations()) streetLamp(o.add(0, 0, 4), m);
    }

    private void fortress(BlockPos o, int r, Palette m, BuildProfile p) {
        int w = Math.max(14, r), d = w, h = Math.max(8, r / 2);
        Palette stone = Palette.fortress();
        shell(o, w, d, h, stone);
        for (int[] t : new int[][]{{-w/2, -d/2}, {w/2, -d/2}, {-w/2, d/2}, {w/2, d/2}}) {
            tower(o.add(t[0], 0, t[1]), 3, h + 4, stone);
        }
        place.accept(o.add(0, 1, -d / 2), airState());
        place.accept(o.add(0, 2, -d / 2), airState());
        place.accept(o.add(0, 3, -d / 2), airState());
    }

    private void grandLibrary(BlockPos b, int r, Palette m) {
        int w = Math.max(10, r), d = Math.max(10, r), h = 8;
        shell(b, w, d, h, m);
        pitchedRoof(b, w, d, h, m);
        for (int x = -w / 2 + 1; x <= w / 2 - 1; x++) {
            placeIfAir(b.add(x, 1, -d / 2 + 1), state("bookshelf"));
            placeIfAir(b.add(x, 2, -d / 2 + 1), state("bookshelf"));
        }
        placeIfAir(b.add(0, 1, 0), state("enchanting_table"));
    }

    private void courthouse(BlockPos b, int r, Palette m) {
        int w = Math.max(9, r), d = Math.max(8, r - 1), h = 7;
        shell(b, w, d, h, m);
        pitchedRoof(b, w, d, h, m);
        placeIfAir(b.add(-2, 1, -d / 2 - 1), m.trim);
        placeIfAir(b.add(-2, 2, -d / 2 - 1), m.trim);
        placeIfAir(b.add(2, 1, -d / 2 - 1), m.trim);
        placeIfAir(b.add(2, 2, -d / 2 - 1), m.trim);
        entranceStoop(b, d, m);
    }

    private void guildhall(BlockPos b, int r, Palette m) {
        shell(b, Math.max(10, r), Math.max(8, r - 1), 7, m);
        pitchedRoof(b, Math.max(10, r), Math.max(8, r - 1), 7, m);
    }

    private void clockTower(BlockPos b, Palette m) {
        tower(b, 2, 14, m);
        placeIfAir(b.add(0, 12, 0), state("sea_lantern"));
        placeIfAir(b.add(0, 15, 0), m.lantern);
    }

    private void monument(BlockPos b, Palette m) {
        for (int y = 0; y < 5; y++) placeIfAir(b.add(0, y, 0), m.trim);
        placeIfAir(b.add(0, 5, 0), state("stone_bricks"));
    }

    private void windmill(BlockPos b, Palette m) {
        tower(b, 2, 10, m);
        for (int i = -3; i <= 3; i++) {
            placeIfAir(b.add(i, 9, 0), state("oak_planks"));
            placeIfAir(b.add(0, 9, i), state("oak_planks"));
        }
    }

    private void waterTower(BlockPos b, Palette m) {
        tower(b, 2, 8, m);
        fill(b.add(-2, 8, -2), b.add(2, 9, 2), state("copper_block"));
    }

    private void marketStall(BlockPos b, Palette m, int variant) {
        placeIfAir(b, m.floor);
        placeIfAir(b.add(1, 0, 0), m.floor);
        placeIfAir(b.add(0, 1, 0), state("oak_fence"));
        placeIfAir(b.add(1, 1, 0), state("oak_fence"));
        placeIfAir(b.add(0, 2, 0), state("white_wool"));
        placeIfAir(b.add(1, 2, 0), state("white_wool"));
        if (variant % 2 == 0) placeIfAir(b.add(0, 1, 1), state("barrel"));
        else placeIfAir(b.add(1, 1, 1), state("chest"));
    }

    private void streetLamp(BlockPos b, Palette m) {
        placeIfAir(b, m.edge);
        placeIfAir(b.add(0, 1, 0), state("oak_fence"));
        placeIfAir(b.add(0, 2, 0), state("oak_fence"));
        placeIfAir(b.add(0, 3, 0), m.lantern);
    }

    private void gatehouse(BlockPos b, Palette m) {
        for (int y = 0; y <= 4; y++) {
            placeIfAir(b.add(-2, y, 0), m.wall);
            placeIfAir(b.add(2, y, 0), m.wall);
        }
        placeIfAir(b.add(-1, 4, 0), m.wall);
        placeIfAir(b.add(0, 4, 0), m.wall);
        placeIfAir(b.add(1, 4, 0), m.wall);
    }

    private void foundationSkirt(BlockPos o, int r, Palette m, int y) {
        for (int a = 0; a < 360; a += 8) {
            double rad = Math.toRadians(a);
            int dx = (int) (Math.cos(rad) * r);
            int dz = (int) (Math.sin(rad) * r);
            BlockState s = (a / 8) % 3 == 0 ? m.edge : state("coarse_dirt");
            terrainPlace(o, dx, dz, s, y);
            terrainPlace(o, dx + (dx > 0 ? 1 : -1), dz, state("dirt"), y);
        }
    }

    private void landscapingRing(BlockPos o, int r, Palette m, int y) {
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI * 2 / 12;
            int dx = (int) (Math.cos(ang) * (r + 3));
            int dz = (int) (Math.sin(ang) * (r + 3));
            if (i % 3 == 0) customTree(o.add(dx, 0, dz), m);
            else if (i % 3 == 1) boulder(o.add(dx, 0, dz));
            else placeIfAir(o.add(dx, 1, dz), state("poppy"));
        }
    }

    private void customTree(BlockPos b, Palette m) {
        for (int y = 0; y < 4; y++) placeIfAir(b.add(0, y, 0), state("oak_log"));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) + Math.abs(z) <= 3) {
                placeIfAir(b.add(x, 3, z), state("oak_leaves"));
                placeIfAir(b.add(x, 4, z), state("oak_leaves"));
            }
        }
        placeIfAir(b.add(0, 5, 0), state("oak_leaves"));
    }

    private void boulder(BlockPos b) {
        placeIfAir(b, state("stone"));
        placeIfAir(b.add(1, 0, 0), state("cobblestone"));
        placeIfAir(b.add(0, 0, 1), state("andesite"));
        placeIfAir(b.add(0, 1, 0), state("stone"));
    }

    private void shell(BlockPos b, int w, int d, int h, Palette m) {
        box(b.add(-w / 2, 0, -d / 2), b.add(w / 2, h, d / 2), m.wall, false);
        fill(b.add(-w / 2 + 1, 0, -d / 2 + 1), b.add(w / 2 - 1, 0, d / 2 - 1), m.floor);
        place.accept(b.add(0, 1, -d / 2), airState());
        place.accept(b.add(0, 2, -d / 2), airState());
    }

    private void pitchedRoof(BlockPos b, int w, int d, int h, Palette m) {
        for (int y = 0; y < 3; y++) {
            int inset = y + 1;
            if (w / 2 - inset < 1 || d / 2 - inset < 1) break;
            box(b.add(-w / 2 + inset, h + y, -d / 2 + inset),
                    b.add(w / 2 - inset, h + y, d / 2 - inset), m.roof, true);
        }
    }

    private void house(BlockPos b, int w, int d, int h, Palette m, int variant, BuildProfile p) {
        shell(b, w, d, h, m);
        pitchedRoof(b, w, d, h, m);
        if (variant % 2 == 0) cornerQuoins(b, w, d, h, m);
        entranceStoop(b, d, m);
        if (p.decorations()) placeIfAir(b.add(0, h + 1, -d / 2 - 1), m.lantern);
        placeIfAir(b.add(w / 2 - 1, h + 1, d / 2 - 1), m.edge);
        placeIfAir(b.add(w / 2 - 1, h + 2, d / 2 - 1), m.edge);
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

    private void plaza(BlockPos b, int r, Palette m) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (x * x + z * z <= r * r) placeIfAir(b.add(x, 0, z), m.edge);
        }
        placeIfAir(b.add(0, 1, 0), state("stone_bricks"));
        placeIfAir(b.add(1, 1, 0), state("stone_bricks"));
        placeIfAir(b.add(-1, 1, 0), state("stone_bricks"));
        placeIfAir(b.add(0, 1, 1), state("stone_bricks"));
        placeIfAir(b.add(0, 1, -1), state("stone_bricks"));
        placeIfAir(b.add(0, 2, 0), state("water"));
    }

    private void cornerQuoins(BlockPos b, int w, int d, int h, Palette m) {
        for (int y = 0; y <= h; y += 2) {
            placeIfAir(b.add(-w / 2, y, -d / 2), m.trim);
            placeIfAir(b.add(w / 2, y, -d / 2), m.trim);
            placeIfAir(b.add(-w / 2, y, d / 2), m.trim);
            placeIfAir(b.add(w / 2, y, d / 2), m.trim);
        }
    }

    private void entranceStoop(BlockPos b, int d, Palette m) {
        placeIfAir(b.add(0, 0, -d / 2 - 1), m.edge);
        placeIfAir(b.add(-1, 0, -d / 2 - 1), m.edge);
        placeIfAir(b.add(1, 0, -d / 2 - 1), m.edge);
        placeIfAir(b.add(0, 0, -d / 2 - 2), m.edge);
    }

    private void windowsFront(BlockPos b, int w, int d, int h, Palette m) {
        for (int x = -w / 2 + 2; x <= w / 2 - 2; x += 3) {
            placeIfAir(b.add(x, 2, -d / 2), state("glass_pane"));
            placeIfAir(b.add(x, 3, -d / 2), state("glass_pane"));
        }
    }

    private void scatterHomes(BlockPos o, int r, Palette m, BuildProfile p, int n) {
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n + 0.2;
            int dx = (int) (Math.cos(ang) * (r * 0.65));
            int dz = (int) (Math.sin(ang) * (r * 0.65));
            house(o.add(dx, 0, dz), 7, 6, 5, m, i, p);
        }
    }

    private void ringRoad(BlockPos o, int r, Palette m, int y) {
        for (int a = 0; a < 360; a += 3) {
            double rad = Math.toRadians(a);
            terrainPlace(o, (int) (Math.cos(rad) * (r - 2)), (int) (Math.sin(rad) * (r - 2)), m.road, y);
        }
        for (int i = -r + 2; i <= r - 2; i++) {
            terrainPlace(o, i, 0, m.road, y);
            terrainPlace(o, 0, i, m.road, y);
        }
    }

    private void box(BlockPos a, BlockPos b, BlockState s, boolean solid) {
        int minX = Math.min(a.getX(), b.getX()), maxX = Math.max(a.getX(), b.getX());
        int minY = Math.min(a.getY(), b.getY()), maxY = Math.max(a.getY(), b.getY());
        int minZ = Math.min(a.getZ(), b.getZ()), maxZ = Math.max(a.getZ(), b.getZ());
        for (int x = minX; x <= maxX; x++)
            for (int y = minY; y <= maxY; y++)
                for (int z = minZ; z <= maxZ; z++) {
                    boolean edge = x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
                    if (solid || edge) placeIfAir(new BlockPos(x, y, z), s);
                }
    }

    private void fill(BlockPos a, BlockPos b, BlockState s) { box(a, b, s, true); }

    private void placeIfAir(BlockPos pos, BlockState s) {
        if (air.test(pos)) place.accept(pos, s);
    }

    private void terrainPlace(BlockPos o, int dx, int dz, BlockState s, int fallbackY) {
        int y = height.apply(o.getX() + dx, o.getZ() + dz);
        if (y < 0) y = fallbackY;
        placeIfAir(new BlockPos(o.getX() + dx, y, o.getZ() + dz), s);
    }

    private static BlockState airState() { return Blocks.AIR.getDefaultState(); }

    private static BlockState state(String id) {
        return Registries.BLOCK.get(Identifier.of("minecraft", id)).getDefaultState();
    }

    private Palette paletteFor(String style) {
        if (style.contains("victorian") || style.contains("palace") || style.contains("manor")) return Palette.victorian();
        if (style.contains("fortress") || style.contains("castle") || style.contains("citadel")) return Palette.fortress();
        if (style.contains("japanese") || style.contains("zen")) return Palette.japanese();
        return Palette.cottage();
    }

    private record Palette(BlockState ground, BlockState edge, BlockState road, BlockState wall, BlockState floor,
                           BlockState roof, BlockState trim, BlockState lantern, BlockState banner) {
        static Palette victorian() {
            return new Palette(st("dirt"), st("stone_bricks"), st("cobblestone"), st("bricks"), st("oak_planks"),
                    st("dark_oak_planks"), st("smooth_stone"), st("lantern"), st("white_banner"));
        }
        static Palette cottage() {
            return new Palette(st("grass_block"), st("cobblestone"), st("dirt_path"), st("oak_planks"), st("oak_planks"),
                    st("spruce_planks"), st("stripped_oak_log"), st("lantern"), st("white_banner"));
        }
        static Palette fortress() {
            return new Palette(st("dirt"), st("stone_bricks"), st("cobblestone"), st("stone_bricks"), st("stone"),
                    st("deepslate"), st("cobbled_deepslate"), st("lantern"), st("gray_banner"));
        }
        static Palette japanese() {
            return new Palette(st("dirt"), st("smooth_stone"), st("gravel"), st("white_terracotta"), st("spruce_planks"),
                    st("dark_oak_planks"), st("stripped_dark_oak_log"), st("lantern"), st("red_banner"));
        }
        private static BlockState st(String id) {
            return Registries.BLOCK.get(Identifier.of("minecraft", id)).getDefaultState();
        }
    }
}
