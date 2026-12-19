package com.bluetruefire.aibuilder;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;

/**
 * BABT 0.9.31-perfect ArchitecturePlanner.
 * Same high-detail craft language on EVERY structure. Full style keyword map.
 * Commands live in AIWorldBuilder and are unchanged.
 */
final class ArchitecturePlanner {
    @FunctionalInterface interface Place { void accept(BlockPos pos, BlockState state); }
    @FunctionalInterface interface AirCheck { boolean test(BlockPos pos); }
    @FunctionalInterface interface HeightFn { int apply(int x, int z); }

    private final Place place;
    private final AirCheck air;
    private final HeightFn height;
    private final Object bannerOverride;
    private final int harborFacing;
    private final int harborDistance;
    private final Integer worldSeaLevel;

    ArchitecturePlanner(Place place, AirCheck air, HeightFn height, Object bannerOverride,
                        int harborFacing, int harborDistance, Integer worldSeaLevel) {
        this.place = place;
        this.air = air;
        this.height = height;
        this.bannerOverride = bannerOverride;
        this.harborFacing = harborFacing;
        this.harborDistance = harborDistance;
        this.worldSeaLevel = worldSeaLevel;
    }

    ArchitecturePlanner(Place place, AirCheck air, HeightFn height, Object bannerOverride,
                        int harborFacing, int harborDistance) {
        this(place, air, height, bannerOverride, harborFacing, harborDistance, null);
    }

    void build(BlockPos o, BuildProfile p) { buildSingle(o, p); }

    private void buildSingle(BlockPos o, BuildProfile p) {
        String style = p.style() == null ? "" : p.style().toLowerCase(Locale.ROOT);
        Palette m = paletteFor(style);
        int r = Math.max(12, Math.min(64, p.radius() > 100 ? 36 : Math.max(12, p.radius() / 3)));
        int y = o.getY();

        if (p.roads() || p.largeArchitecture() || r >= 18) ringRoad(o, r, m, y);

        boolean civ = p.largeArchitecture() || r >= 30 || p.buildings() >= 50
                || contains(style, "civilization", "civilisation", "kingdom", "empire", "megacity", "capital");
        boolean victorian = contains(style, "victorian", "palace", "manor", "chateau", "mansion", "estate", "villa");
        boolean fortress = contains(style, "fortress", "castle", "citadel", "keep", "stronghold", "medieval");
        boolean village = contains(style, "village", "hamlet", "cottage", "rustic", "farmhouse");
        boolean gothic = contains(style, "gothic", "dark fantasy", "blackstone", "dwarven");
        boolean desert = contains(style, "desert", "sandstone", "arab", "mayan", "aztec", "jungle");
        boolean asian = contains(style, "japanese", "pagoda", "torii", "cherry", "zen", "chinese");
        boolean industrial = contains(style, "industrial", "steampunk", "sci-fi", "scifi", "modern", "factory");
        boolean nordic = contains(style, "nordic", "viking", "scandinavian");
        boolean roman = contains(style, "roman", "imperial", "renaissance", "greek");

        if (civ) {
            civilizationLayout(o, r, m, p, y);
        } else if (victorian) {
            victorianPalace(o, Math.max(10, Math.min(22, r)), m, p);
        } else if (fortress || gothic) {
            fortressBuild(o, r, m, p);
        } else if (village) {
            villageBuild(o, r, m, p);
        } else if (desert) {
            villageBuild(o, r, m, p);
            if (contains(style, "pyramid", "mayan", "aztec")) stepPyramid(o, Math.max(6, r / 3), m);
        } else if (asian || industrial || nordic || roman) {
            villageBuild(o, r, m, p);
            if (industrial) windmill(o.add(-r / 2, 0, 0), m);
        } else {
            house(o, Math.max(5, r / 2), Math.max(4, r / 2 - 1), Math.max(5, 4 + r / 5), m, 0, p);
            if (p.buildings() >= 8 || contains(style, "town", "city")) {
                scatterHomes(o, r, m, p, Math.min(14, Math.max(4, p.buildings() / 6)));
            }
        }

        if (r >= 12) {
            foundationSkirtRing(o, r, m, y);
            if (p.landscaping()) landscapingRing(o, r, m, y);
        }
    }

    private void house(BlockPos b, int w, int d, int h, Palette m, int variant, BuildProfile p) {
        w = Math.max(3, w);
        d = Math.max(3, d);
        h = Math.max(4, h);
        fill(b.add(-w - 1, -2, -d - 1), b.add(w + 1, -1, d + 1), m.stone);
        fill(b.add(-w, -1, -d), b.add(w, -1, d), m.floor);
        shell(b, w, d, h, m.wall);
        for (int yy = 0; yy <= h; yy++) {
            place.accept(b.add(-w, yy, -d), m.trim);
            place.accept(b.add(w, yy, -d), m.trim);
            place.accept(b.add(-w, yy, d), m.trim);
            place.accept(b.add(w, yy, d), m.trim);
        }
        fill(b.add(-w + 1, 0, -d + 1), b.add(w - 1, 0, d - 1), m.floor);
        fill(b.add(-w + 1, 1, -d + 1), b.add(w - 1, h - 1, d - 1), airState());
        int stepX = Math.max(2, w / 2);
        for (int x = -w + 1; x <= w - 1; x += stepX) {
            placeIfAir(b.add(x, 2, -d), m.glass);
            if (h > 5) placeIfAir(b.add(x, Math.min(h - 1, 4), -d), m.glass);
            placeIfAir(b.add(x, 2, d), m.glass);
        }
        int stepZ = Math.max(2, d / 2);
        for (int z = -d + 2; z <= d - 2; z += stepZ) {
            placeIfAir(b.add(-w, 2, z), m.glass);
            placeIfAir(b.add(w, 2, z), m.glass);
        }
        place.accept(b.add(0, 1, -d), airState());
        place.accept(b.add(0, 2, -d), airState());
        place.accept(b.add(0, 0, -d - 1), m.stone);
        place.accept(b.add(-1, 0, -d - 1), m.stone);
        place.accept(b.add(1, 0, -d - 1), m.stone);
        place.accept(b.add(0, 0, -d - 2), m.stone);
        placeIfAir(b.add(-1, 3, -d - 1), m.slab);
        placeIfAir(b.add(0, 3, -d - 1), m.slab);
        placeIfAir(b.add(1, 3, -d - 1), m.slab);
        placeIfAir(b.add(-2, 2, -d), m.lantern);
        placeIfAir(b.add(2, 2, -d), m.lantern);
        for (int yy = 1; yy <= h; yy += Math.max(2, h / 2)) {
            line(b.add(-w, yy, -d), b.add(w, yy, -d), m.trim);
            line(b.add(-w, yy, d), b.add(w, yy, d), m.trim);
        }
        pitchedRoof(b, w, d, h, m);
        placeIfAir(b.add(Math.max(1, w - 1), h + 1, Math.max(1, d - 1)), m.stone);
        placeIfAir(b.add(Math.max(1, w - 1), h + 2, Math.max(1, d - 1)), m.stone);
        for (int yy = 0; yy <= h; yy += 2) {
            place.accept(b.add(-w, yy, -d), m.trim);
            place.accept(b.add(w, yy, -d), m.trim);
            place.accept(b.add(-w, yy, d), m.trim);
            place.accept(b.add(w, yy, d), m.trim);
        }
        if (p.decorations()) {
            placeIfAir(b.add(0, 1, 0), state("crafting_table"));
            if (variant % 3 == 0) placeIfAir(b.add(1, 1, 1), state("chest"));
        }
    }

    private void victorianPalace(BlockPos b, int r, Palette m, BuildProfile p) {
        int w = Math.max(8, Math.min(14, r));
        int d = Math.max(7, Math.min(12, (int)(r * 0.85)));
        int h = Math.max(8, Math.min(13, r));
        house(b, w, d, h, m, 0, p);
        int ww = Math.max(4, w / 2), wd = Math.max(4, d / 2), wh = Math.max(6, h - 2);
        house(b.add(-(w + ww + 1), 0, 0), ww, wd, wh, m, 1, p);
        house(b.add(w + ww + 1, 0, 0), ww, wd, wh, m, 2, p);
        house(b.add(0, 0, d + wd + 1), Math.max(5, w - 1), ww, wh, m, 3, p);
        int tr = Math.max(2, r / 6), th = h + 5;
        tower(b.add(-w, 0, -d), tr, th, m);
        tower(b.add(w, 0, -d), tr, th, m);
        tower(b.add(-w, 0, d), tr, th, m);
        tower(b.add(w, 0, d), tr, th, m);
        for (int x = -w - 2; x <= w + 2; x++) {
            placeIfAir(b.add(x, 0, -d - 3), m.stone);
            placeIfAir(b.add(x, 0, -d - 4), m.stone);
            if (x % 3 == 0) placeIfAir(b.add(x, 1, -d - 4), m.trim);
        }
        if (p.decorations()) {
            placeIfAir(b.add(0, h + 2, -d - 1), m.lantern);
            placeIfAir(b.add(-w - 1, 2, -d - 1), m.banner);
            placeIfAir(b.add(w + 1, 2, -d - 1), m.banner);
        }
        if (p.buildings() >= 6 || contains(p.style().toLowerCase(Locale.ROOT), "village", "town", "hamlet")) {
            int n = Math.min(12, Math.max(4, p.buildings() / 5));
            for (int i = 0; i < n; i++) {
                double ang = i * 2.3999632297 + 0.5;
                int dx = (int)Math.round(Math.cos(ang) * (w + 16));
                int dz = (int)Math.round(Math.sin(ang) * (d + 16));
                house(b.add(dx, 0, dz), 4 + (i % 3), 4 + (i % 2), 5 + (i % 2), m, i + 11, p);
            }
        }
    }

    private void fortressBuild(BlockPos o, int r, Palette m, BuildProfile p) {
        int w = Math.max(8, Math.min(16, r)), d = w, h = Math.max(7, r / 2 + 2);
        house(o, w, d, h, m, 0, p);
        for (int[] t : new int[][]{{-w, -d}, {w, -d}, {-w, d}, {w, d}}) {
            tower(o.add(t[0], 0, t[1]), 3, h + 4, m);
        }
        for (int x = -w; x <= w; x++) {
            placeIfAir(o.add(x, 1, -d - 2), m.wall);
            placeIfAir(o.add(x, 2, -d - 2), m.wall);
        }
    }

    private void villageBuild(BlockPos o, int r, Palette m, BuildProfile p) {
        plaza(o, Math.max(4, r / 5), m);
        int n = Math.min(16, Math.max(5, p.buildings() / 5));
        scatterHomes(o, r, m, p, n);
        marketStall(o.add(4, 0, 3), m, 0);
        marketStall(o.add(-4, 0, 3), m, 1);
        if (p.decorations()) {
            streetLamp(o.add(0, 0, 5), m);
            streetLamp(o.add(5, 0, 0), m);
        }
        if (p.commercial() || p.buildings() >= 20) {
            house(o.add(r / 2, 0, 0), 6, 5, 6, m, 50, p);
        }
    }

    private void civilizationLayout(BlockPos o, int r, Palette m, BuildProfile p, int y) {
        plaza(o, Math.max(6, r / 5), m);
        house(o.add(0, 0, -r / 2), Math.max(6, r / 5), Math.max(6, r / 5), 8, m, 0, p);
        house(o.add(r / 3, 0, -r / 2), Math.max(5, r / 6), Math.max(5, r / 6), 7, m, 1, p);
        tower(o.add(-r / 3, 0, -r / 2), 2, 14, m);
        for (int i = -2; i <= 2; i++) {
            marketStall(o.add(r / 2 + i * 4, 0, -3), m, i);
            marketStall(o.add(r / 2 + i * 4, 0, 3), m, i + 5);
        }
        house(o.add(r / 2, 0, 0), Math.max(6, r / 5), Math.max(5, r / 6), 7, m, 2, p);
        scatterHomes(o.add(0, 0, r / 2), Math.max(8, r / 3), m, p, Math.min(16, Math.max(6, p.buildings() / 6)));
        windmill(o.add(-r / 2, 0, 0), m);
        for (int i = -r + 2; i <= r - 2; i++) {
            terrainPlace(o, i, 0, m.road, y);
            terrainPlace(o, 0, i, m.road, y);
        }
        for (int i = -r + 6; i <= r - 6; i += 6) {
            streetLamp(o.add(i, 0, 2), m);
            streetLamp(o.add(2, 0, i), m);
        }
        for (int[] g : new int[][]{{0, -r + 1}, {0, r - 1}, {-r + 1, 0}, {r - 1, 0}}) {
            gatehouse(o.add(g[0], 0, g[1]), m);
        }
    }

    private void stepPyramid(BlockPos b, int tiers, Palette m) {
        for (int t = 0; t < tiers; t++) {
            int s = tiers - t;
            fill(b.add(-s, t, -s), b.add(s, t, s), m.stone);
        }
    }

    private void scatterHomes(BlockPos o, int r, Palette m, BuildProfile p, int n) {
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n + 0.15;
            int dx = (int)(Math.cos(ang) * (r * 0.65));
            int dz = (int)(Math.sin(ang) * (r * 0.65));
            house(o.add(dx, 0, dz), 4 + (i % 3), 4 + (i % 2), 5 + (i % 3), m, i, p);
        }
    }

    private void tower(BlockPos b, int r, int h, Palette m) {
        for (int y = 0; y <= h; y++) {
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) == r || y == 0 || y == h) {
                    placeIfAir(b.add(x, y, z), y == h ? m.roof : m.wall);
                }
            }
        }
        placeIfAir(b.add(0, h + 1, 0), m.lantern);
    }

    private void shell(BlockPos b, int w, int d, int h, BlockState wall) {
        box(b.add(-w, 0, -d), b.add(w, h, d), wall, false);
    }

    private void pitchedRoof(BlockPos b, int w, int d, int h, Palette m) {
        for (int y = 0; y < 3; y++) {
            int inset = y + 1;
            if (w - inset < 1 || d - inset < 1) break;
            box(b.add(-w + inset, h + y, -d + inset), b.add(w - inset, h + y, d - inset), m.roof, true);
        }
    }

    private void plaza(BlockPos b, int r, Palette m) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (x * x + z * z <= r * r) placeIfAir(b.add(x, 0, z), m.stone);
        }
        placeIfAir(b.add(0, 1, 0), m.stone);
        placeIfAir(b.add(1, 1, 0), m.stone);
        placeIfAir(b.add(-1, 1, 0), m.stone);
        placeIfAir(b.add(0, 1, 1), m.stone);
        placeIfAir(b.add(0, 1, -1), m.stone);
        placeIfAir(b.add(0, 2, 0), state("water"));
    }

    private void marketStall(BlockPos b, Palette m, int variant) {
        placeIfAir(b, m.floor);
        placeIfAir(b.add(1, 0, 0), m.floor);
        placeIfAir(b.add(0, 1, 0), m.fence);
        placeIfAir(b.add(1, 1, 0), m.fence);
        placeIfAir(b.add(0, 2, 0), state("white_wool"));
        placeIfAir(b.add(1, 2, 0), state("white_wool"));
        placeIfAir(b.add(variant % 2, 1, 1), variant % 2 == 0 ? state("barrel") : state("chest"));
    }

    private void streetLamp(BlockPos b, Palette m) {
        placeIfAir(b, m.stone);
        placeIfAir(b.add(0, 1, 0), m.fence);
        placeIfAir(b.add(0, 2, 0), m.fence);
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

    private void windmill(BlockPos b, Palette m) {
        tower(b, 2, 10, m);
        for (int i = -3; i <= 3; i++) {
            placeIfAir(b.add(i, 9, 0), m.floor);
            placeIfAir(b.add(0, 9, i), m.floor);
        }
    }

    private void foundationSkirtRing(BlockPos o, int r, Palette m, int y) {
        for (int a = 0; a < 360; a += 10) {
            double rad = Math.toRadians(a);
            int dx = (int)(Math.cos(rad) * r);
            int dz = (int)(Math.sin(rad) * r);
            terrainPlace(o, dx, dz, (a / 10) % 2 == 0 ? m.stone : state("coarse_dirt"), y);
        }
    }

    private void landscapingRing(BlockPos o, int r, Palette m, int y) {
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI * 2 / 12;
            int dx = (int)(Math.cos(ang) * (r + 3));
            int dz = (int)(Math.sin(ang) * (r + 3));
            if (i % 3 == 0) {
                for (int yy = 0; yy < 4; yy++) placeIfAir(o.add(dx, yy, dz), state("oak_log"));
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                    if (Math.abs(x) + Math.abs(z) <= 3) {
                        placeIfAir(o.add(dx + x, 3, dz + z), state("oak_leaves"));
                        placeIfAir(o.add(dx + x, 4, dz + z), state("oak_leaves"));
                    }
                }
            } else if (i % 3 == 1) {
                placeIfAir(o.add(dx, 0, dz), state("stone"));
                placeIfAir(o.add(dx + 1, 0, dz), state("cobblestone"));
                placeIfAir(o.add(dx, 1, dz), state("andesite"));
            } else {
                placeIfAir(o.add(dx, 1, dz), m.plant);
            }
        }
    }

    private void ringRoad(BlockPos o, int r, Palette m, int y) {
        for (int a = 0; a < 360; a += 4) {
            double rad = Math.toRadians(a);
            terrainPlace(o, (int)(Math.cos(rad) * (r - 2)), (int)(Math.sin(rad) * (r - 2)), m.road, y);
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

    private void line(BlockPos a, BlockPos b, BlockState s) {
        int dx = Integer.compare(b.getX(), a.getX());
        int dy = Integer.compare(b.getY(), a.getY());
        int dz = Integer.compare(b.getZ(), a.getZ());
        int n = Math.max(Math.abs(b.getX() - a.getX()), Math.max(Math.abs(b.getY() - a.getY()), Math.abs(b.getZ() - a.getZ())));
        for (int i = 0; i <= n; i++) placeIfAir(a.add(dx * i, dy * i, dz * i), s);
    }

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

    private static boolean contains(String text, String... keys) {
        for (String k : keys) if (text.contains(k)) return true;
        return false;
    }

    private Palette paletteFor(String style) {
        String s = style.toLowerCase(Locale.ROOT);
        if (contains(s, "victorian", "palace", "manor", "chateau", "mansion", "estate", "villa")) return Palette.victorian();
        if (contains(s, "gothic", "dark fantasy", "blackstone", "dwarven", "necropolis")) return Palette.gothic();
        if (contains(s, "fortress", "castle", "citadel", "keep", "medieval", "stronghold")) return Palette.fortress();
        if (contains(s, "desert", "sandstone", "arab", "oasis")) return Palette.desert();
        if (contains(s, "mayan", "aztec", "jungle", "pyramid")) return Palette.jungle();
        if (contains(s, "japanese", "pagoda", "torii", "cherry", "zen", "chinese")) return Palette.japanese();
        if (contains(s, "steampunk", "brass", "industrial", "factory", "sci-fi", "scifi", "modern")) return Palette.industrial();
        if (contains(s, "nordic", "viking", "scandinavian")) return Palette.nordic();
        if (contains(s, "roman", "imperial", "renaissance", "greek")) return Palette.roman();
        if (contains(s, "coastal", "harbor", "harbour", "seaside", "port")) return Palette.coastal();
        return Palette.cottage();
    }

    private record Palette(BlockState ground, BlockState stone, BlockState road, BlockState wall, BlockState floor,
                           BlockState roof, BlockState glass, BlockState trim, BlockState door, BlockState fence,
                           BlockState lantern, BlockState plant, BlockState slab, BlockState banner) {
        static Palette victorian() {
            return of("grass_block", "stone_bricks", "cobblestone", "bricks", "oak_planks",
                    "dark_oak_planks", "glass_pane", "smooth_stone", "oak_door", "oak_fence",
                    "lantern", "rose_bush", "stone_brick_slab", "white_banner");
        }
        static Palette cottage() {
            return of("grass_block", "cobblestone", "dirt_path", "oak_planks", "oak_planks",
                    "spruce_planks", "glass_pane", "stripped_oak_log", "oak_door", "oak_fence",
                    "lantern", "poppy", "oak_slab", "white_banner");
        }
        static Palette fortress() {
            return of("dirt", "stone_bricks", "cobblestone", "stone_bricks", "stone",
                    "deepslate", "glass_pane", "cobbled_deepslate", "iron_door", "iron_bars",
                    "lantern", "fern", "stone_brick_slab", "gray_banner");
        }
        static Palette gothic() {
            return of("dirt", "deepslate", "cobbled_deepslate", "blackstone", "polished_blackstone",
                    "deepslate", "glass_pane", "polished_blackstone", "iron_door", "iron_bars",
                    "soul_lantern", "wither_rose", "blackstone_slab", "purple_banner");
        }
        static Palette desert() {
            return of("sand", "sandstone", "smooth_sandstone", "sandstone", "smooth_sandstone",
                    "cut_sandstone", "glass_pane", "chiseled_sandstone", "oak_door", "oak_fence",
                    "lantern", "dead_bush", "sandstone_slab", "yellow_banner");
        }
        static Palette jungle() {
            return of("grass_block", "mossy_cobblestone", "cobblestone", "jungle_log", "jungle_planks",
                    "jungle_leaves", "glass_pane", "mossy_stone_bricks", "jungle_door", "jungle_fence",
                    "lantern", "fern", "jungle_slab", "lime_banner");
        }
        static Palette japanese() {
            return of("grass_block", "stone", "gravel", "white_terracotta", "spruce_planks",
                    "dark_oak_planks", "glass_pane", "stripped_dark_oak_log", "spruce_door", "spruce_fence",
                    "lantern", "pink_petals", "dark_oak_slab", "red_banner");
        }
        static Palette industrial() {
            return of("gravel", "stone", "cobblestone", "bricks", "spruce_planks",
                    "copper_block", "glass_pane", "iron_block", "spruce_door", "iron_bars",
                    "lantern", "orange_tulip", "brick_slab", "orange_banner");
        }
        static Palette nordic() {
            return of("grass_block", "cobblestone", "dirt_path", "spruce_log", "spruce_planks",
                    "spruce_planks", "glass_pane", "stripped_spruce_log", "spruce_door", "spruce_fence",
                    "lantern", "fern", "spruce_slab", "blue_banner");
        }
        static Palette roman() {
            return of("grass_block", "stone_bricks", "smooth_stone", "quartz_block", "smooth_quartz",
                    "quartz_block", "glass_pane", "chiseled_quartz_block", "oak_door", "oak_fence",
                    "lantern", "azure_bluet", "quartz_slab", "white_banner");
        }
        static Palette coastal() {
            return of("sand", "stone", "sandstone", "white_terracotta", "birch_planks",
                    "prismarine", "glass_pane", "smooth_stone", "birch_door", "birch_fence",
                    "lantern", "cornflower", "birch_slab", "light_blue_banner");
        }
        private static Palette of(String... ids) {
            return new Palette(st(ids[0]), st(ids[1]), st(ids[2]), st(ids[3]), st(ids[4]),
                    st(ids[5]), st(ids[6]), st(ids[7]), st(ids[8]), st(ids[9]),
                    st(ids[10]), st(ids[11]), st(ids[12]), st(ids[13]));
        }
        private static BlockState st(String id) {
            return Registries.BLOCK.get(Identifier.of("minecraft", id)).getDefaultState();
        }
    }
}
