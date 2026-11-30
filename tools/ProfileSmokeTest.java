package com.bluetruefire.aibuilder;

public final class ProfileSmokeTest {
    public static void main(String[] args) {
        String[] prompts = {
            "Build a small village 300x300",
            "Create a mega city 2,500 x 2,000",
            "Make a large civilization 2.5k x 2k",
            "Build a 10000x8000 fortress",
            "Build a flammable only jungle village with no End blocks"
        };
        for (String prompt : prompts) {
            BuildProfile p = BuildProfile.interpret(prompt);
            BuildProfile d = BuildProfile.decode(p.encode());
            if (!d.equals(p)) {
                throw new AssertionError("Profile round-trip failed: " + prompt);
            }
            System.out.println(prompt + " => radius=" + p.radius() + ", footprint=" + (p.radius() * 2 + 1));
        }
        if (BuildProfile.parseFootprintRadius("2,500 x 2,000") != 1250) throw new AssertionError("comma dimensions");
        if (BuildProfile.parseFootprintRadius("2.5k x 2k") != 1250) throw new AssertionError("k dimensions");
        if (!BuildProfile.interpret(prompts[4]).flammableOnly()) throw new AssertionError("flammable rule");
        if (!BuildProfile.interpret(prompts[4]).forbidEnd()) throw new AssertionError("End restriction");
        if (!BuildProfile.interpret("A coastal trade city with white walls and blue-gray roofs").style().equals("coastal light")) throw new AssertionError("coastal palette cue");
        if (!BuildProfile.interpret("A black and gray capital with purple accents").style().equals("gothic dark fantasy")) throw new AssertionError("dark capital palette cue");
        if (!BuildProfile.isSingleStructureRequest("Build one enormous castle")) throw new AssertionError("single castle not recognized");
        if (!BuildProfile.isSingleStructureRequest("Build a small library")) throw new AssertionError("single library not recognized");
        if (!BuildProfile.isSingleStructureRequest("Build a lighthouse at the harbor")) throw new AssertionError("single lighthouse at harbor not recognized");
        if (!BuildProfile.isSingleStructureRequest("Build a prison")) throw new AssertionError("single prison not recognized");
        if (BuildProfile.isSingleStructureRequest("Build a castle and village with 100 houses")) throw new AssertionError("settlement incorrectly treated as a single structure");
        if (BuildProfile.isSingleStructureRequest("Build a coastal trading city with a harbor")) throw new AssertionError("city incorrectly treated as a single structure");
        System.out.println("All profile smoke checks passed.");
    }
}
