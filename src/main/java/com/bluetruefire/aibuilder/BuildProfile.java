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
        else if (radius == 0 && containsAny(t, "civilization", "civilisation", "kingdom", "empire", "megacity", "mega city")) radius = 900 + wordCount(t) * 3;
        else if (radius == 0 && containsAny(t, "massive", "enormous", "huge", "giant", "capital", "unstable", "extreme")) radius = 280 + wordCount(t) * 3;
        else if (radius == 0 && containsAny(t, "large", "major", "great", "city")) radius = 180;
        else if (radius == 0 && containsAny(t, "small", "tiny", "village", "hamlet")) radius = 45;
        else if (radius == 0) radius = 90;
        if (containsAny(t, "small starter", "15x15", "starter pack")) radius = Math.max(radius, 15);
        if (containsAny(t, "medium hub", "35x35")) radius = Math.max(radius, 35);
        if (containsAny(t, "large spawn", "75x75")) radius = Math.max(radius, 75);
        if (containsAny(t, "mega kingdom", "150x150")) radius = Math.max(radius, 150);
        if (containsAny(t, "spawn", "hub", "server spawn")) radius = Math.max(radius, 48);
        radius = Math.max(18, Math.min(4096, radius));
        radius = RegionalLayoutPlanner.requiredRadius(t, radius);

        int buildings = containsAny(t, "thousands", "dense", "densely populated") ? 900 :
                containsAny(t, "civilization", "civilisation", "kingdom", "empire", "megacity") ? 450 :
                containsAny(t, "massive", "enormous", "huge", "capital", "unstable") ? 320 :
                containsAny(t, "city", "large") ? 160 :
                containsAny(t, "village", "small", "tiny") ? 24 : 80;
        if (t.matches(".*\\b\\d{2,4}\\s+(houses|homes|buildings).*")) buildings = Math.min(1800, extractCount(t, buildings, "houses|homes|buildings"));

        if (containsAny(t, "victorian") && containsAny(t, "village")) buildings = Math.max(buildings, 40);
        if (containsAny(t, "palace") && containsAny(t, "village")) buildings = Math.max(buildings, 36);
        String style = firstStyle(t);
        boolean harbor = RegionalLayoutPlanner.needsWaterApproach(t);
        boolean fortified = containsAny(t, "fortress", "fortified", "castle", "citadel", "walled", "defensive", "stronghold");
        boolean mountain = containsAny(t, "mountain", "cliff", "highland", "mountaintop");
        boolean underground = containsAny(t, "underground", "subterranean", "cavern", "deep below", "mine", "hidden beneath");
        boolean portal = containsAny(t, "nether portal", "portal");
        boolean commercial = containsAny(t, "market", "trade", "trading", "shops", "commerce", "merchant", "economy", "bazaar", "spawn", "hub", "civilization", "civilisation", "kingdom", "empire");
        boolean roads = !containsAny(t, "no roads", "isolated structures") && (containsAny(t, "roads", "streets", "avenues", "paths", "city", "town", "village", "capital") || buildings > 30);
        boolean plaza = containsAny(t, "plaza", "square", "courtyard", "forum", "marketplace", "town center") || commercial;
        boolean landmark = containsAny(t, "landmark", "monument", "tower", "cathedral", "temple", "keep", "palace", "capital", "victorian", "manor");
        boolean decorations = !containsAny(t, "minimal detail", "simple", "basic");
        boolean landscaping = !containsAny(t, "barren", "industrial only", "no landscaping");
        boolean largeArchitecture = containsAny(t, "grand", "massive", "enormous", "monumental", "luxurious", "fortress", "castle", "palace", "victorian", "civilization", "kingdom");
        boolean flammableOnly = containsAny(t, "flammable only", "only flammable", "all construction materials must be flammable");
        boolean forbidEnd = containsAny(t, "no end blocks", "no end materials", "overworld and nether only", "no end");
        boolean preserveExisting = containsAny(t, "preserve existing", "build onto", "extend the existing", "do not destroy existing", "keep existing builds");
        return new BuildProfile(radius, buildings, style, roads, commercial, plaza, fortified, landmark,
                harbor, mountain, underground, portal, decorations, landscaping, largeArchitecture, flammableOnly, forbidEnd, preserveExisting, description.hashCode());
    }

    private static String firstStyle(String t) {
        if (containsAny(t, "victorian", "palace", "manor", "chateau", "mansion", "estate", "villa")) return "victorian palace";
        if (containsAny(t, "white walls", "blue-gray roofs", "blue grey roofs", "coastal trade city", "light coastal", "harbor town", "harbour town", "seaside", "port town")) return "coastal light";
        if (containsAny(t, "black and gray", "black and grey", "purple accents", "blackstone", "deepslate exterior", "black gray purple", "gothic", "dark fantasy", "gothic fantasy", "dwarven", "dwarf", "necropolis", "undead")) return "gothic dark fantasy";
        if (containsAny(t, "mayan", "maya", "aztec", "jungle", "pyramid", "temple complex")) return "mayan jungle";
        if (containsAny(t, "nordic", "viking", "scandinavian", "longhouse", "fjord")) return "nordic";
        if (containsAny(t, "desert", "arab", "middle eastern", "sandstone", "oasis", "souk")) return "desert sandstone";
        if (containsAny(t, "roman", "imperial", "colosseum", "forum", "greek", "hellenic", "parthenon")) return "roman imperial";
        if (containsAny(t, "renaissance", "venetian", "baroque", "rococo")) return "renaissance";
        if (containsAny(t, "medieval", "medieval european", "feudal", "castle", "fortress", "keep", "citadel", "stronghold", "knight")) return "medieval european";
        if (containsAny(t, "steampunk", "brass", "clockwork", "airship")) return "steampunk industrial";
        if (containsAny(t, "industrial", "factory", "warehouse", "foundry")) return "industrial";
        if (containsAny(t, "sci-fi", "scifi", "futuristic", "cyber", "space age", "modern", "contemporary")) return "industrial";
        if (containsAny(t, "japanese", "pagoda", "torii", "cherry", "zen", "samurai", "shinto", "chinese", "east asian")) return "japanese timber";
        if (containsAny(t, "rustic", "cottagecore", "cottage", "farmhouse", "cabin", "homestead")) return "medieval european";
        if (containsAny(t, "elven", "elf", "fairy", "enchanted", "wizard", "mage", "arcane", "observatory", "academy")) return "custom fantasy";
        if (containsAny(t, "civilization", "civilisation", "kingdom", "empire", "capital", "megacity")) return "medieval european";
        if (containsAny(t, "village", "hamlet", "town")) return "medieval european";
        return "custom fantasy";
    }

    static boolean isSingleStructureRequest(String description) {
        String t = description.toLowerCase(Locale.ROOT);
        if (containsAny(t, "city", "town", "village", "hamlet", "settlement", "civilization", "civilisation",
                "empire", "kingdom", "district", "neighborhood", "neighbourhood", "houses", "homes",
                "multiple buildings", "several buildings", "regional", "underwater city",
                "farming settlement", "buildings across", "with a village", "with a town")) return false;
        return containsAny(t, "castle", "fortress", "keep", "tower", "watchtower", "lighthouse", "cathedral",
                "temple", "palace", "victorian", "manor", "chateau", "house", "cottage", "farmhouse", "barn", "windmill", "bridge", "gatehouse",
                "monument", "statue", "warehouse", "armory", "armoury", "jail", "church", "library", "blacksmith",
                "inn", "tavern", "stable", "workshop", "observatory", "arena", "barracks", "prison");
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
        return 0;
    }
    private static int extractCount(String t, int fallback, String pattern) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(\\d{2,4})\\s+(?:" + pattern + ")\\b").matcher(t);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
    }
    private static int wordCount(String t) { return t.isBlank() ? 0 : t.trim().split("\\s+").length; }
    private static boolean containsAny(String t, String... values) { for (String v : values) if (t.contains(v)) return true; return false; }
}
