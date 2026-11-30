package com.bluetruefire.aibuilder;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI planner client. Local Ollama is the default and needs no API key or paid service.
 * OpenAI-compatible remote mode is optional and only used when explicitly configured.
 * The model proposes semantic settings only; Minecraft-side validation remains authoritative.
 */
final class AIPlannerClient {
    private static final String DEFAULT_PROVIDER = "ollama";
    private static final String DEFAULT_ENDPOINT = "http://localhost:11434/api/generate";
    private static final String DEFAULT_MODEL = "llama3.1:8b";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final Pattern OUTPUT_TEXT = Pattern.compile("\\\"output_text\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"");

    private final String provider;
    private final String apiKey;
    private final String endpoint;
    private final String model;

    private AIPlannerClient(String provider, String apiKey, String endpoint, String model) {
        this.provider = provider;
        this.apiKey = apiKey;
        this.endpoint = endpoint;
        this.model = model;
    }

    static AIPlannerClient from(Path configDir) throws IOException {
        Files.createDirectories(configDir);
        Path config = configDir.resolve("ai-provider.properties");
        String provider = System.getenv().getOrDefault("BABT_AI_PROVIDER", DEFAULT_PROVIDER);
        String key = System.getenv().getOrDefault("OPENAI_API_KEY", "");
        String endpoint = DEFAULT_ENDPOINT;
        String model = DEFAULT_MODEL;
        if (Files.exists(config)) {
            for (String line : Files.readAllLines(config, StandardCharsets.UTF_8)) {
                int eq = line.indexOf('=');
                if (eq <= 0 || line.trim().startsWith("#")) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if (k.equals("provider") && !v.isBlank()) provider = v.toLowerCase();
                if (k.equals("api_key") && !v.isBlank()) key = v;
                if (k.equals("endpoint") && !v.isBlank()) endpoint = v;
                if (k.equals("model") && !v.isBlank()) model = v;
            }
        }
        if (provider.equals("openai")) {
            if (endpoint.equals(DEFAULT_ENDPOINT)) endpoint = "https://api.openai.com/v1/responses";
            if (model.equals(DEFAULT_MODEL)) model = "gpt-4.1-mini";
        } else {
            provider = "ollama";
            if (endpoint.equals("https://api.openai.com/v1/responses")) endpoint = DEFAULT_ENDPOINT;
        }
        return new AIPlannerClient(provider, key, endpoint, model);
    }

    boolean configured() { return provider.equals("ollama") || !apiKey.isBlank(); }
    boolean isLocal() { return provider.equals("ollama"); }
    String model() { return model; }
    String provider() { return provider; }
    String endpoint() { return endpoint; }

    CompletableFuture<BuildProfile> interpret(String description) {
        if (!configured()) return CompletableFuture.failedFuture(new IllegalStateException(
                "Remote AI is selected but no API key is configured. For free local AI, set provider=ollama."));
        String prompt = """
                Interpret the Minecraft building request into exactly one JSON object. Return JSON only.
                Do not output Markdown. The Minecraft mod validates all blocks and performs all construction.
                Preserve the user's intent; do not invent a civilization name. Scale and complexity must match the request.
                Do not add an entire city when the user only requests one building.
                Keys: radius(integer 18..4096), buildings(integer 4..1800), style(string), roads(boolean),
                commercial(boolean), plaza(boolean), fortified(boolean), landmark(boolean), harbor(boolean),
                mountain(boolean), underground(boolean), portal(boolean), decorations(boolean), landscaping(boolean),
                largeArchitecture(boolean), flammableOnly(boolean), forbidEnd(boolean), preserveExisting(boolean), seed(integer).
                radius is the approximate half-width of the planned build area. Prefer the explicit dimensions requested by the user.
                Do not claim that a plan contains multiple distinct settlements unless they are actually laid out separately.
                Only set preserveExisting true when explicitly requested. If no End blocks are allowed, set forbidEnd true.
                If all construction materials must be flammable, set flammableOnly true.

                USER REQUEST:
                """ + description;
        final String body;
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofMinutes(3));
        if (isLocal()) {
            body = "{\"model\":" + json(model) + ",\"prompt\":" + json(prompt)
                    + ",\"system\":" + json("You are BABT's Minecraft build planner. Output valid JSON only.")
                    + ",\"format\":\"json\",\"stream\":false}";
        } else {
            requestBuilder.header("Authorization", "Bearer " + apiKey);
            body = "{\"model\":" + json(model) + ",\"input\":[{\"role\":\"system\",\"content\":"
                    + json("You are BABT's Minecraft build planner. Return valid JSON only.")
                    + "},{\"role\":\"user\",\"content\":" + json(prompt) + "}]}";
        }
        HttpRequest request = requestBuilder.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(response -> {
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String hint = isLocal() ? " Is Ollama running, and have you downloaded the model with `ollama pull " + model + "`?" : "";
                throw new IllegalStateException("AI provider returned HTTP " + response.statusCode() + "." + hint);
            }
            String output = isLocal() ? extractStringField(response.body(), "response") : extractOpenAIOutput(response.body());
            return parseProfile(output, description);
        });
    }

    private static String extractOpenAIOutput(String body) {
        Matcher m = OUTPUT_TEXT.matcher(body);
        if (m.find()) return unescape(m.group(1));
        return extractStringField(body, "text");
    }

    private static String extractStringField(String body, String field) {
        Matcher m = Pattern.compile("\\\"" + Pattern.quote(field) + "\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"").matcher(body);
        if (m.find()) return unescape(m.group(1));
        throw new IllegalStateException("AI provider returned no '" + field + "' text. Check the endpoint and model configuration.");
    }

    private static BuildProfile parseProfile(String json, String original) {
        int radius = clamp(integer(json, "radius", 90), 18, 4096);
        int explicitRadius = BuildProfile.parseFootprintRadius(original.toLowerCase(java.util.Locale.ROOT));
        if (explicitRadius > 0) radius = clamp(explicitRadius, 18, 4096);
        radius = RegionalLayoutPlanner.requiredRadius(original, radius);
        int buildings = clamp(integer(json, "buildings", 80), 4, 1800);
        String style = string(json, "style", "custom fantasy");
        String inferredStyle = BuildProfile.interpret(original).style();
        if (!inferredStyle.equals("custom fantasy")) style = inferredStyle;
        boolean roads = bool(json, "roads", true), commercial = bool(json, "commercial", false), plaza = bool(json, "plaza", false);
        boolean fortified = bool(json, "fortified", false), landmark = bool(json, "landmark", false), harbor = bool(json, "harbor", false) || RegionalLayoutPlanner.needsWaterApproach(original);
        boolean mountain = bool(json, "mountain", false), underground = bool(json, "underground", false) || original.toLowerCase(java.util.Locale.ROOT).matches(".*(underground|subterranean|cavern|hidden beneath|directly beneath).*"), portal = bool(json, "portal", false) || original.toLowerCase(java.util.Locale.ROOT).contains("portal");
        boolean decorations = bool(json, "decorations", true), landscaping = bool(json, "landscaping", true), large = bool(json, "largeArchitecture", false);
        String originalLower = original.toLowerCase(java.util.Locale.ROOT);
        boolean flammable = bool(json, "flammableOnly", false) || originalLower.contains("flammable only") || originalLower.contains("all construction materials must be flammable");
        boolean noEnd = bool(json, "forbidEnd", false) || originalLower.contains("no end") || originalLower.contains("overworld and nether only");
        boolean preserve = bool(json, "preserveExisting", false) || originalLower.contains("preserve existing") || originalLower.contains("build onto");
        int seed = integer(json, "seed", original.hashCode());
        return new BuildProfile(radius, buildings, style, roads, commercial, plaza, fortified, landmark, harbor,
                mountain, underground, portal, decorations, landscaping, large, flammable, noEnd, preserve, seed);
    }

    private static int integer(String j, String k, int d) { Matcher m=Pattern.compile("\\\""+Pattern.quote(k)+"\\\"\\s*:\\s*(-?\\d+)").matcher(j); return m.find()?Integer.parseInt(m.group(1)):d; }
    private static boolean bool(String j, String k, boolean d) { Matcher m=Pattern.compile("\\\""+Pattern.quote(k)+"\\\"\\s*:\\s*(true|false)").matcher(j); return m.find()?Boolean.parseBoolean(m.group(1)):d; }
    private static String string(String j, String k, String d) { Matcher m=Pattern.compile("\\\""+Pattern.quote(k)+"\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"").matcher(j); return m.find()?unescape(m.group(1)):d; }
    private static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    private static String json(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\r","\\r").replace("\n","\\n")+"\"";}
    private static String unescape(String s){return s.replace("\\n","\n").replace("\\r","\r").replace("\\t","\t").replace("\\\"","\"").replace("\\\\","\\");}
}
