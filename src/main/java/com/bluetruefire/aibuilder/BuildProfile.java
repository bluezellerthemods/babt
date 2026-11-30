package com.bluetruefire.aibuilder;

import java.util.Locale;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Immutable semantic interpretation of a natural-language settlement description. */
record BuildProfile(int radius, int buildings, String style, boolean roads, boolean commercial,
                    boolean plaza, boolean fortified, boolean landmark, boolean harbor,
                    boolean mountain, boolean underground, boolean portal, boolean decorations,
                    boolean landscaping, boolean largeArchitecture, boolean flammableOnly, boolean forbidEnd, boolean preserveExisting, int seed) {

    String encode() {
        String raw = String.join("|", Integer.toString(radius), Integer.toString(buildings), Base64.getUrlEncoder().withoutPadding().encodeToString(style.getBytes(StandardCharsets.UTF_8)),
                Boolean.toString(roads), Boolean.toString(commercial), Boolean.toString(plaza),
                Boolean.toString(fortified), Boolean.toString(landmark), Boolean.toString(harbor),
                Boolean.toString(mountain), Boolean.toString(underground), Boolean.toString(portal),
                Boolean.toString(decorations), Boolean.toString(landscaping), Boolean.toString(largeArchitecture),
                Boolean.toString(flammableOnly), Boolean.toString(forbidEnd), Boolean.toString(preserveExisting), Integer.toString(seed));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    static BuildProfile decode(String encoded) {
        String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        String[] v = raw.split("\\|", -1);
        if (v.length != 19) throw new IllegalArgumentException("Invalid saved build profile");
        return new BuildProfile(Integer.parseInt(v[0]), Integer.parseInt(v[1]), new String(Base64.getUrlDecoder().decode(v[2]), StandardCharsets.UTF_8),
                Boolean.parseBoolean(v[3]), Boolean.parseBoolean(v[4]), Boolean.parseBoolean(v[5]),
                Boolean.parseBoolean(v[6]), Boolean.parseBoolean(v[7]), Boolean.parseBoolean(v[8]),
                Boolean.parseBoolean(v[9]), Boolean.parseBoolean(v[10]), Boolean.parseBoolean(v[11]),
                Boolean.parseBoolean(v[12]), Boolean.parseBoolean(v[13]), Boolean.parseBoolean(v[14]),
                Boolean.parseBoolean(v[15]), Boolean.parseBoolean(v[16]), Boolean.parseBoolean(v[17]), Integer.parseInt(v[18]));
    }

    static BuildProfile interpret(String description) {
        String t = description.toLowerCase(Locale.ROOT);
        int radius = parseFootprintRadius(t);
        if (radius == 0 && containsAny(t, "2500", "2,500", "2.5k x 2.5k", "2.5kx2.5k")) radius = 1250;
        else if (radius == 0 && containsAny(t, "massive", "enormous", "huge", "giant", "capital", "megacity")) radius = 220 + wordCount(t) * 2;
        else if (radius == 0 && containsAny(t, "large", "major", "great")) radius = 150;
        else if (radius == 0 && containsAny(t, "small", "tiny", "village", "hamlet")) radius = 45;
        else if (radius == 0) radius = 90;
        radius = Math.max(18, Math.min(4096, radius));
        radius = RegionalLayoutPlanner.requiredRadius(t, radius);

        int buildings = containsAny(t, "thousands", "dense", "densely populated") ? 700 :
                containsAny(t, "massive", "enormous", "huge", "capital") ? 260 :
                containsAny(t, "village", "small", "tiny") ? 24 : 80;
        if (t.matches(".*\\b\\d{2,4}\\s+(houses|homes|buildings).*")) buildings = Math.min(1800, extractCount(t, buildings, "houses|homes|buildings"));

        String style = firstStyle(t);
        boolean harbor = RegionalLayoutPlanner.needsWaterApproach(t);
        boolean fortified = containsAny(t, "fortress", "fortified", "castle", "citadel", "walled", "defensive", "stronghold");
        boolean mountain = containsAny(t, "mountain", "cliff", "highland", "mountaintop");
        boolean underground = containsAny(t, "underground", "subterranean", "cavern", "deep below", "mine", "hidden beneath");
        boolean portal = containsAny(t, "nether portal", "portal");
        boolean commercial = containsAny(t, "market", "trade", "trading", "shops", "commerce", "merchant", "economy", "bazaar");
        boolean roads = !containsAny(t, "no roads", "isolated structures") && (containsAny(t, "roads", "streets", "avenues", "paths", "city", "town", "village", "capital") || buildings > 30);
        boolean plaza = containsAny(t, "plaza", "square", "courtyard", "forum", "marketplace", "town center") || commercial;
        boolean landmark = containsAny(t, "landmark", "monument", "tower", "cathedral", "temple", "keep", "palace", "capital");
        boolean decorations = !containsAny(t, "minimal detail", "simple", "basic");
        boolean landscaping = !containsAny(t, "barren", "industrial only", "no landscaping");
        boolean largeArchitecture = containsAny(t, "grand", "massive", "enormous", "monumental", "luxurious", "fortress", "castle");
        boolean flammableOnly = containsAny(t, "flammable only", "only flammable", "all construction materials must be flammable");
        boolean forbidEnd = containsAny(t, "no end blocks", "no end materials", "overworld and nether only", "no end");
        boolean preserveExisting = containsAny(t, "preserve existing", "build onto", "extend the existing", "do not destroy existing", "keep existing builds");

        // --- Smart assumptions: fill in what a non-builder left unsaid ---
        boolean settlement = containsAny(t, "village", "hamlet", "town", "city", "settlement", "civilization", "civilisation", "kingdom", "empire");
        boolean single = isSingleStructureRequest(description);

        // Settlements get living-town defaults unless the player forbade them.
        if (settlement) {
            roads = roads || !containsAny(t, "no roads");
            decorations = decorations || !containsAny(t, "minimal detail", "simple", "basic");
            landscaping = landscaping || !containsAny(t, "barren", "no landscaping");
            if (containsAny(t, "village", "hamlet", "town") && !containsAny(t, "no plaza", "no square")) plaza = true;
            if (containsAny(t, "city", "capital") && !commercial) commercial = true;
            if (containsAny(t, "city", "capital", "town") && !landmark) landmark = true;
        }
        // Castles / forts always read as defended landmarks.
        if (containsAny(t, "castle", "fortress", "keep", "citadel", "stronghold")) {
            fortified = true;
            landmark = true;
            largeArchitecture = true;
            if (radius < 40 && parseFootprintRadius(t) == 0) radius = Math.max(radius, 48);
        }
        // Cottages / houses: cozy defaults.
        if (containsAny(t, "cottage", "farmhouse", "cabin", "house") && single) {
            decorations = true;
            landscaping = true;
            if (parseFootprintRadius(t) == 0) radius = Math.min(radius, 28);
            buildings = 1;
        }
        // Farms imply fields + a few work buildings.
        if (containsAny(t, "farm", "farming", "barn", "wheat", "crop")) {
            landscaping = true;
            if (!single) buildings = Math.max(buildings, 12);
        }
        // Ports / coast without explicit "no harbor".
        if (containsAny(t, "coast", "coastal", "beach", "seaside", "port", "dock", "harbour", "harbor") && !containsAny(t, "no harbor", "no harbour", "inland only")) {
            harbor = true;
        }
        // Churches / temples become landmarks.
        if (containsAny(t, "church", "cathedral", "temple", "chapel", "mosque", "shrine")) {
            landmark = true;
            decorations = true;
        }
        // Default style when the player only named a structure type.
        if ("custom fantasy".equals(style)) {
            if (containsAny(t, "castle", "fortress", "keep", "knight", "kingdom")) style = "medieval european";
            else if (containsAny(t, "lighthouse", "coast", "coastal", "port", "dock", "harbor", "harbour", "beach")) style = "coastal light";
            else if (containsAny(t, "pyramid", "jungle", "temple")) style = "mayan jungle";
            else if (containsAny(t, "longhouse", "viking", "nordic")) style = "nordic";
            else if (containsAny(t, "sand", "desert", "oasis")) style = "desert sandstone";
            else if (containsAny(t, "cottage", "farm", "village", "hamlet", "town", "barn")) style = "medieval european";
            else if (containsAny(t, "factory", "warehouse", "industrial", "steam")) style = "industrial";
            else if (settlement) style = "medieval european"; // safe, readable default for vague towns
        }
        // Single named structures should not explode into a 80-house city.
        if (single) {
            buildings = 1;
            roads = containsAny(t, "roads", "streets", "path");
            commercial = false;
            if (parseFootprintRadius(t) == 0 && radius > 60) radius = Math.min(radius, 56);
        }

        return new BuildProfile(radius, buildings, style, roads, commercial, plaza, fortified, landmark,
                harbor, mountain, underground, portal, decorations, landscaping, largeArchitecture, flammableOnly, forbidEnd, preserveExisting, t.hashCode());
    }

    private static String firstStyle(String t) {
        if (containsAny(t, "white walls", "blue-gray roofs", "blue grey roofs", "coastal trade city", "light coastal")) return "coastal light";
        if (containsAny(t, "black and gray", "black and grey", "purple accents", "blackstone", "deepslate exterior", "black gray purple")) return "gothic dark fantasy";
        if (containsAny(t, "mayan", "maya", "aztec", "jungle")) return "mayan jungle";
        if (containsAny(t, "nordic", "viking", "scandinavian")) return "nordic";
        if (containsAny(t, "gothic", "dark fantasy", "gothic fantasy")) return "gothic dark fantasy";
        if (containsAny(t, "desert", "arab", "middle eastern", "sandstone")) return "desert sandstone";
        if (containsAny(t, "roman", "imperial")) return "roman imperial";
        if (containsAny(t, "renaissance", "venetian")) return "renaissance";
        if (containsAny(t, "medieval", "medieval european", "feudal")) return "medieval european";
        if (containsAny(t, "industrial", "steampunk")) return "industrial";
        if (containsAny(t, "japanese", "asian", "pagoda", "torii")) return "custom fantasy";
        if (containsAny(t, "modern", "contemporary")) return "industrial";
        return "custom fantasy";
    }

    /** Detect a request for one primary structure, not a settlement or regional build. */
    static boolean isSingleStructureRequest(String description) {
        String t = description.toLowerCase(Locale.ROOT);
        if (containsAny(t, "city", "town", "village", "hamlet", "settlement", "civilization", "civilisation",
                "empire", "kingdom", "district", "neighborhood", "neighbourhood", "houses", "homes",
                "multiple buildings", "several buildings", "regional", "underwater city",
                "farming settlement", "buildings across", "with a village", "with a town")) return false;
        return containsAny(t, "castle", "fortress", "keep", "tower", "watchtower", "lighthouse", "cathedral",
                "temple", "palace", "house", "cottage", "farmhouse", "barn", "windmill", "bridge", "gatehouse",
                "monument", "statue", "warehouse", "armory", "armoury", "jail", "church", "library", "blacksmith",
                "inn", "tavern", "stable", "workshop", "observatory", "arena", "barracks", "prison", "correctional facility");
    }

    static int parseFootprintRadius(String t) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<!\\d)(\\d{1,6}(?:,\\d{3})?)\\s*[xX]\\s*(\\d{1,6}(?:,\\d{3})?)(?!\\d)").matcher(t);
        if (m.find()) {
            try {
                int width = Integer.parseInt(m.group(1).replace(",", ""));
                int depth = Integer.parseInt(m.group(2).replace(",", ""));
                return (int)Math.ceil(Math.max(width, depth) / 2.0);
            } catch (NumberFormatException ignored) { return 0; }
        }
        java.util.regex.Matcher shorthand = java.util.regex.Pattern.compile("(?i)(?<!\\d)(\\d+(?:\\.\\d+)?)\\s*k\\s*[xX]\\s*(\\d+(?:\\.\\d+)?)\\s*k(?!\\w)").matcher(t);
        if (shorthand.find()) {
            try { return (int)Math.ceil(Math.max(Double.parseDouble(shorthand.group(1)), Double.parseDouble(shorthand.group(2))) * 500.0); }
            catch (NumberFormatException ignored) { return 0; }
        }
        java.util.regex.Matcher oneShorthand = java.util.regex.Pattern.compile("(?i)(?<!\\d)(\\d+(?:\\.\\d+)?)\\s*k\\s*[xX]\\s*(\\d{2,6})(?!\\d)").matcher(t);
        if (oneShorthand.find()) {
            try { return (int)Math.ceil(Math.max(Double.parseDouble(oneShorthand.group(1)) * 1000.0, Double.parseDouble(oneShorthand.group(2))) / 2.0); }
            catch (NumberFormatException ignored) { return 0; }
        }
        return 0;
    }
    private static int extractCount(String t, int fallback, String pattern) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(\\d{2,4})\\s+(?:" + pattern + ")\\b").matcher(t);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
    }
    private static int wordCount(String t) { return t.isBlank() ? 0 : t.trim().split("\\s+").length; }
    private static boolean containsAny(String t, String... values) { for (String v : values) if (t.contains(v)) return true; return false; }
}
