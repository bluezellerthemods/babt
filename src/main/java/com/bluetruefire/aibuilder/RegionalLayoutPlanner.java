package com.bluetruefire.aibuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic regional site solver. This class deliberately has no Minecraft dependencies so
 * that distance, direction, and footprint constraints can be tested without launching a game.
 * Facing values follow BABT's cardinal convention: 0 east, 1 south, 2 west, 3 north.
 */
final class RegionalLayoutPlanner {
    private RegionalLayoutPlanner() {}

    enum Role { CAPITAL, FARMING_SETTLEMENT, UNDERWATER_SETTLEMENT, HOLLOW, PRISON }

    record Site(Role role, int dx, int dz, int radius, int buildings, String style) {}
    record Layout(List<Site> sites, int coastFacing, int requiredRadius, boolean needsRiver,
                  boolean needsArtificialOcean, boolean layeredCapital, boolean hasHollow,
                  boolean hasPrison, int prisonDx, int prisonDz) {
        Layout { sites = List.copyOf(sites); }
    }

    static boolean isRegionalRequest(String description) {
        String t = description.toLowerCase(Locale.ROOT);
        int roles = 0;
        if (contains(t, "capital", "main city", "surface city")) roles++;
        if (contains(t, "farming settlement", "farm settlement", "agricultural settlement")) roles++;
        if (contains(t, "underwater city", "underwater settlement", "ocean city", "undersea city")) roles++;
        if (contains(t, "underground complex", "underground city", "subterranean", "directly beneath")) roles++;
        if (contains(t, "prison", "correctional facility")) roles++;
        boolean relation = contains(t, "opposite side", "512 blocks", "900 blocks", "100 blocks offshore",
                "river between", "directly beneath", "connected by a tunnel", "regional civilization",
                "multiple settlements", "several settlements", "connected settlements");
        return roles >= 2 && relation;
    }


    static boolean isUnderwaterRequest(String description) {
        String t = description.toLowerCase(Locale.ROOT);
        return contains(t, "underwater city", "underwater settlement", "ocean city", "undersea city", "underwater civilization", "submerged city");
    }

    static boolean needsWaterApproach(String description) {
        String t = description.toLowerCase(Locale.ROOT);
        return contains(t, "harbor", "harbour", "port", "coastal", "seaside", "fishing", "merchant ships", "naval", "offshore")
                || isUnderwaterRequest(t);
    }

    /** Exact upper estimate for the circular, column-filled artificial basin used by the builder. */
    static long estimatedArtificialOceanPlacements(int radius, int verticalBlocks) {
        if (radius < 0 || verticalBlocks < 1) return Long.MAX_VALUE;
        long r2 = (long) radius * radius;
        long columns = 0;
        for (int x = -radius; x <= radius; x++) {
            long x2 = (long) x * x;
            if (x2 > r2) continue;
            long z = (long) Math.floor(Math.sqrt(r2 - x2));
            columns += 2L * z + 1L;
        }
        if (columns > Long.MAX_VALUE / verticalBlocks) return Long.MAX_VALUE;
        return columns * verticalBlocks;
    }

    static int requiredRadius(String description, int baseRadius) {
        String t = description.toLowerCase(Locale.ROOT);
        if (!isRegionalRequest(t)) return baseRadius;
        int radius = Math.max(baseRadius, 1200);
        if (contains(t, "2,500", "2500", "2.5k")) radius = Math.max(radius, 1250);
        return Math.min(4096, radius);
    }

    static Layout solve(String description, int coastFacing, int baseRadius) { return solve(description, coastFacing, baseRadius, -1); }

    static Layout solve(String description, int coastFacing, int baseRadius, int coastDistance) {
        String t = description.toLowerCase(Locale.ROOT);
        boolean capital = contains(t, "capital", "main city", "surface city");
        boolean farm = contains(t, "farming settlement", "farm settlement", "agricultural settlement");
        boolean underwater = contains(t, "underwater city", "underwater settlement", "ocean city", "undersea city");
        boolean hollow = contains(t, "underground complex", "underground city", "subterranean", "directly beneath");
        boolean prison = contains(t, "prison", "correctional facility");
        boolean river = farm && contains(t, "river");
        boolean layered = capital && contains(t, "cake-like", "stacked civilization", "stacked layers", "layered capital");

        // If no coast direction can be measured, use east only as a deterministic artificial-ocean
        // fallback and record that the basin must be constructed rather than claiming a real coast.
        int facing = coastFacing >= 0 && coastFacing <= 3 ? coastFacing : 0;
        int[] coast = direction(facing);
        int[] inland = direction((facing + 2) & 3);
        List<Site> sites = new ArrayList<>();
        int capitalRadius = capital ? 250 : Math.max(90, Math.min(220, baseRadius / 2));
        if (capital) sites.add(new Site(Role.CAPITAL, 0, 0, capitalRadius,
                contains(t, "400-500 houses", "400-500 houses", "450 houses", "500 houses") ? 450 : 260,
                contains(t, "mayan", "aztec", "jungle") ? "mayan jungle" : "custom fantasy"));
        if (farm) {
            int farmRadius = dimensionRadiusNear(t, "300x300", 150);
            // Keep the farming settlement's center at least 512 blocks from the capital.
            sites.add(new Site(Role.FARMING_SETTLEMENT, inland[0] * 512, inland[1] * 512,
                    farmRadius, 80, "rural farming"));
        }
        if (underwater) {
            int underwaterRadius = dimensionRadiusNear(t, "350x350", 175);
            // 250 capital radius + 100 offshore gap + 175 settlement radius.
            int minimumNonOverlap = capital ? capitalRadius + 100 + underwaterRadius : 525;
            int measuredCoastOffset = coastDistance >= 0 ? coastDistance + 100 + underwaterRadius : minimumNonOverlap;
            int distance = Math.max(minimumNonOverlap, measuredCoastOffset);
            sites.add(new Site(Role.UNDERWATER_SETTLEMENT, coast[0] * distance, coast[1] * distance,
                    underwaterRadius, 100, "underwater glass"));
        }
        if (hollow) sites.add(new Site(Role.HOLLOW, 0, 0, Math.max(48, Math.min(120, baseRadius / 3)), 30, "underground fortress"));
        int prisonDx = 0, prisonDz = 0;
        if (prison) {
            int[] side = direction((facing + 1) & 3);
            prisonDx = side[0] * 900;
            prisonDz = side[1] * 900;
            sites.add(new Site(Role.PRISON, prisonDx, prisonDz, 200, 0, "reinforced prison"));
        }
        int extent = baseRadius;
        for (Site site : sites) extent = Math.max(extent, Math.max(Math.abs(site.dx()), Math.abs(site.dz())) + site.radius());
        extent = Math.min(4096, extent);
        return new Layout(sites, facing, Math.max(requiredRadius(description, baseRadius), extent), river,
                underwater && (coastFacing < 0 || coastDistance < 0), layered, hollow, prison, prisonDx, prisonDz);
    }

    static int[] direction(int facing) {
        return switch (Math.floorMod(facing, 4)) {
            case 0 -> new int[]{1, 0};
            case 1 -> new int[]{0, 1};
            case 2 -> new int[]{-1, 0};
            default -> new int[]{0, -1};
        };
    }

    private static int dimensionRadius(String text, int fallback) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(\\d{2,5})\\s*[xX]\\s*(\\d{2,5})").matcher(text);
        if (m.find()) return Math.max(18, Math.min(600, (int)Math.ceil(Math.max(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))) / 2.0)));
        return fallback;
    }
    private static int dimensionRadiusNear(String text, String dimension, int fallback) {
        int at = text.indexOf(dimension);
        if (at < 0) return fallback;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(\\d{2,5})\\s*[xX]\\s*(\\d{2,5})").matcher(text.substring(at));
        if (!m.find()) return fallback;
        return Math.max(18, Math.min(600, (int)Math.ceil(Math.max(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))) / 2.0)));
    }
    private static boolean contains(String text, String... values) { for (String value : values) if (text.contains(value)) return true; return false; }
}
