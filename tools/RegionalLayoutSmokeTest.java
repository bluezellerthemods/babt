package com.bluetruefire.aibuilder;

public final class RegionalLayoutSmokeTest {
    public static void main(String[] args) {
        String prompt = "Build a capital with 400-500 houses, a 300x300 farming settlement on the opposite side 512 blocks inland, " +
                "a 350x350 underwater city 100 blocks offshore, a 50-block-wide river between the capital and farms, " +
                "an underground complex directly beneath the capital, and a 400x400 prison 900 blocks from the underground complex connected by a tunnel.";
        if (!RegionalLayoutPlanner.isRegionalRequest(prompt)) throw new AssertionError("regional request not detected");
        BuildProfile profile = BuildProfile.interpret(prompt);
        if (profile.radius() < 1200) throw new AssertionError("regional radius does not include prison and buffers: " + profile.radius());
        RegionalLayoutPlanner.Layout layout = RegionalLayoutPlanner.solve(prompt, 0, profile.radius());
        RegionalLayoutPlanner.Site farm = layout.sites().stream().filter(s -> s.role() == RegionalLayoutPlanner.Role.FARMING_SETTLEMENT).findFirst().orElseThrow();
        RegionalLayoutPlanner.Site underwater = layout.sites().stream().filter(s -> s.role() == RegionalLayoutPlanner.Role.UNDERWATER_SETTLEMENT).findFirst().orElseThrow();
        RegionalLayoutPlanner.Site prison = layout.sites().stream().filter(s -> s.role() == RegionalLayoutPlanner.Role.PRISON).findFirst().orElseThrow();
        if (Math.max(Math.abs(farm.dx()), Math.abs(farm.dz())) != 512) throw new AssertionError("farm center not 512 blocks from capital");
        if (Math.max(Math.abs(underwater.dx()), Math.abs(underwater.dz())) != 525) throw new AssertionError("underwater center doesn't include 100-block offshore gap");
        RegionalLayoutPlanner.Layout measuredCoast = RegionalLayoutPlanner.solve(prompt, 0, profile.radius(), 350);
        RegionalLayoutPlanner.Site offshore = measuredCoast.sites().stream().filter(s -> s.role() == RegionalLayoutPlanner.Role.UNDERWATER_SETTLEMENT).findFirst().orElseThrow();
        if (Math.max(Math.abs(offshore.dx()), Math.abs(offshore.dz())) != 625) throw new AssertionError("measured coast offset was not applied");
        if (Math.max(Math.abs(prison.dx()), Math.abs(prison.dz())) != 900) throw new AssertionError("prison center not 900 blocks from Hollow");
        if (farm.radius() != 150 || underwater.radius() != 175 || prison.radius() != 200) throw new AssertionError("footprint radius mismatch");
        if (!layout.needsRiver() || !layout.hasHollow() || !layout.hasPrison()) throw new AssertionError("missing regional features");
        long basin175 = RegionalLayoutPlanner.estimatedArtificialOceanPlacements(175, 31);
        long basin250 = RegionalLayoutPlanner.estimatedArtificialOceanPlacements(250, 31);
        if (basin175 <= 0 || basin250 <= basin175) throw new AssertionError("artificial basin estimate is not monotonic");
        if (basin175 > 4_500_000L) throw new AssertionError("expected 350x350 basin to fit the planned budget reserve: " + basin175);
        System.out.println("Regional layout smoke checks passed: radius=" + profile.radius() + ", sites=" + layout.sites().size());
    }
}
