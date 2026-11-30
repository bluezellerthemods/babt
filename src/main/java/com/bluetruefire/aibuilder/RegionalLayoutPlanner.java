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

        int facing = coastFacing >= 0 && coastFacing <= 3 ? coastFacing : 0;
        int[] coast = direction(facing);
        int[] inland = direction((facing + 2) & 3);
        List<Site> sites = new ArrayList<>();
        int capitalRadius = capital ? 250 : Math.max(90, Math.min(220, baseRadius / 2));

        if (capital) sites.add(new Site(Role.CAPITAL, 0, 0, capitalRadius, layered ? 220 : 160, layered ? "layered capital" : "capital"));
        if (farm) sites.add(new Site(Role.FARMING_SETTLEMENT, inland[0] * 512, inland[1] * 512, 120, 48, "farming"));
        if (underwater) {
            int dist = coastDistance > 0 ? coastDistance + 100 : 100;
            sites.add(new Site(Role.UNDERWATER_SETTLEMENT, coast[0] * dist, coast[1] * dist, 90, 36, "underwater"));
        }
        int prisonDx = 0, prisonDz = 0;
        if (hollow) sites.add(new Site(Role.HOLLOW, 0, 0, Math.max(40, capitalRadius / 3), 20, "hollow"));
        if (prison) {
            prisonDx = coast[0] * 200;
            prisonDz = coast[1] * 200;
            sites.add(new Site(Role.PRISON, prisonDx, prisonDz, 60, 16, "prison"));
        }

        boolean artificial = underwater && coastFacing < 0;
        int required = requiredRadius(t, baseRadius);
        return new Layout(sites, facing, required, river, artificial, layered, hollow, prison, prisonDx, prisonDz);
    }

    private static int[] direction(int facing) {
        return switch (facing) {
            case 0 -> new int[]{1, 0};
            case 1 -> new int[]{0, 1};
            case 2 -> new int[]{-1, 0};
            default -> new int[]{0, -1};
        };
    }

    private static boolean contains(String t, String... values) {
        for (String v : values) if (t.contains(v)) return true;
        return false;
    }
}
