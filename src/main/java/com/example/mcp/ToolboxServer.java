package com.example.mcp;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

/**
 * A tiny MCP server that exposes a handful of "tools" an AI client can call.
 *
 * Big picture: an MCP server is just a program that speaks the MCP protocol
 * (JSON-RPC messages) over some transport. Here the transport is STDIO, meaning
 * the client launches this program and talks to it through its standard
 * input/output streams. That is why this server has no main loop you write
 * yourself -- the SDK reads requests, calls your tool handler, and writes the
 * reply back.
 *
 * GOLDEN RULE for STDIO servers: never print to System.out. stdout is the
 * protocol channel; one stray println corrupts the JSON-RPC stream. Use
 * System.err for any logging (see log() below).
 */
public class ToolboxServer {

    public static void main(String[] args) throws InterruptedException {
        // 1. Transport: speak JSON-RPC over stdin/stdout.
        var transport = new StdioServerTransportProvider(McpJsonDefaults.getMapper());

        // 2. Build the server, declare capabilities, and register the tools.
        McpSyncServer server = McpServer.sync(transport)
                .serverInfo("java-toolbox", "0.1.0")
                .capabilities(ServerCapabilities.builder()
                        .tools(true)
                        .logging()
                        .build())
                .tools(addTool(), currentTimeTool(), reverseTextTool(), multiplyTool(), greetingTool(), weatherTool())
                .build();

        // 3. Shut down cleanly when the client/process stops.
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));

        // 4. The transport handles requests on its own threads, so just keep
        //    the main thread alive until the process is killed.
        log("java-toolbox MCP server started. Waiting for requests...");
        new CountDownLatch(1).await();
    }

    // ------------------------------------------------------------------
    // Tool 1: add two numbers.  Shows how to declare typed arguments.
    // ------------------------------------------------------------------
    private static SyncToolSpecification addTool() {
        // The input schema is plain JSON-Schema, expressed as nested Maps.
        // The client uses it to know what arguments the tool accepts.
        Tool tool = Tool.builder("add",
                        Map.of(
                            "type", "object",
                            "properties", Map.of(
                                "a", Map.of("type", "number", "description", "First number"),
                                "b", Map.of("type", "number", "description", "Second number")),
                            "required", List.of("a", "b")))
                .description("Add two numbers and return the sum.")
                .build();

        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    double a = asDouble(request.arguments().get("a"));
                    double b = asDouble(request.arguments().get("b"));
                    double sum = a + b;
                    return CallToolResult.builder()
                            .content(List.of(new TextContent("Sum = " + format(sum))))
                            .build();
                })
                .build();
    }

    private static SyncToolSpecification multiplyTool() {
        // The input schema is plain JSON-Schema, expressed as nested Maps.
        // The client uses it to know what arguments the tool accepts.
        Tool tool = Tool.builder("multiply",
                        Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "a", Map.of("type", "number", "description", "First number"),
                                        "b", Map.of("type", "number", "description", "Second number")),
                                "required", List.of("a", "b")))
                .description("Multiply two numbers and return the product.")
                .build();

        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    double a = asDouble(request.arguments().get("a"));
                    double b = asDouble(request.arguments().get("b"));
                    double product = a * b;
                    return CallToolResult.builder()
                            .content(List.of(new TextContent("Product = " + format(product))))
                            .build();
                })
                .build();
    }


    // ------------------------------------------------------------------
    // Tool 2: current time.  Shows a tool that takes no arguments.
    // ------------------------------------------------------------------
    private static SyncToolSpecification currentTimeTool() {
        Tool tool = Tool.builder("current_time",
                        Map.of("type", "object", "properties", Map.of()))
                .description("Return the current date and time on the server.")
                .build();

        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    String now = ZonedDateTime.now()
                            .format(DateTimeFormatter.RFC_1123_DATE_TIME);
                    return CallToolResult.builder()
                            .content(List.of(new TextContent(now)))
                            .build();
                })
                .build();
    }

    // ------------------------------------------------------------------
    // Tool 3: reverse text.  Shows validation + returning a tool error.
    // ------------------------------------------------------------------
    private static SyncToolSpecification reverseTextTool() {
        Tool tool = Tool.builder("reverse_text",
                        Map.of(
                            "type", "object",
                            "properties", Map.of(
                                "text", Map.of("type", "string", "description", "Text to reverse")),
                            "required", List.of("text")))
                .description("Reverse the characters in a string.")
                .build();

        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    Object text = request.arguments().get("text");
                    if (text == null) {
                        // A "tool-level" error: the model sees it and can retry.
                        return CallToolResult.builder()
                                .content(List.of(new TextContent("Error: 'text' is required.")))
                                .isError(true)
                                .build();
                    }
                    String reversed = new StringBuilder(text.toString()).reverse().toString();
                    return CallToolResult.builder()
                            .content(List.of(new TextContent(reversed)))
                            .build();
                })
                .build();
    }

    private static SyncToolSpecification greetingTool() {
        Tool tool = Tool.builder("greeting",
                        Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "name", Map.of("type", "string", "description", "Person to greet"),
                                        "formal", Map.of("type", "boolean", "description", "Flag to determine formal or informal greeting")),
                                "required", List.of("name")))
                .description("Greet a person by name. Set formal=true for a formal greeting, otherwise casual.")
                .build();

        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    Object name = request.arguments().get("name");
                    // 'name' is required by the schema, so the SDK validates it before
                    // we get here. This null check is just defensive belt-and-braces.
                    if (name == null) {
                        return CallToolResult.builder()
                                .content(List.of(new TextContent("Error: 'name' is required.")))
                                .isError(true)
                                .build();
                    }
                    // 'formal' is declared as a boolean, so it arrives as a Java Boolean.
                    // Boolean.TRUE.equals(...) is null-safe: missing and false behave the same.
                    boolean formal = Boolean.TRUE.equals(request.arguments().get("formal"));
                    String greeting = formal ? "Good day, " : "Hello, ";
                    return CallToolResult.builder()
                            .content(List.of(new TextContent(greeting + name)))
                            .build();
                })
                .build();
    }
    // ------------------------------------------------------------------
    // Tool 6: weather.  The real point of MCP -- wrap an external system.
    // Uses Open-Meteo (free, no API key). Two calls: city -> coordinates,
    // then coordinates -> current weather.
    // ------------------------------------------------------------------
    private static SyncToolSpecification weatherTool() {
        Tool tool = Tool.builder("weather",
                        Map.of(
                            "type", "object",
                            "properties", Map.of(
                                "city", Map.of("type", "string", "description", "City name, e.g. 'London'")),
                            "required", List.of("city")))
                .description("Get the current weather for a city (temperature, wind, conditions).")
                .build();

        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    String city = String.valueOf(request.arguments().get("city"));
                    try {
                        // 1. Geocode: turn the city name into latitude/longitude.
                        String geoUrl = "https://geocoding-api.open-meteo.com/v1/search?count=1&name="
                                + URLEncoder.encode(city, StandardCharsets.UTF_8);
                        JsonNode geo = JSON.readTree(httpGet(geoUrl));
                        JsonNode place = geo.path("results").path(0);
                        if (place.isMissingNode() || place.path("latitude").isMissingNode()) {
                            return toolError("Could not find a city named '" + city + "'.");
                        }
                        double lat = place.path("latitude").asDouble();
                        double lon = place.path("longitude").asDouble();
                        String resolved = place.path("name").asString() + ", " + place.path("country").asString();

                        // 2. Forecast: fetch the current weather at those coordinates.
                        String wxUrl = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
                                + "&longitude=" + lon
                                + "&current=temperature_2m,wind_speed_10m,weather_code";
                        JsonNode current = JSON.readTree(httpGet(wxUrl)).path("current");
                        double temp = current.path("temperature_2m").asDouble();
                        double wind = current.path("wind_speed_10m").asDouble();
                        int code = current.path("weather_code").asInt();

                        // 3. One-line summary -- only the fields we care about.
                        String summary = String.format(
                                "%s: %s, %.1f°C, wind %.0f km/h.",
                                resolved, describeWeather(code), temp, wind);
                        return CallToolResult.builder()
                                .content(List.of(new TextContent(summary)))
                                .build();
                    } catch (Exception e) {
                        // Network/parse failure -> recoverable tool error, not a crash.
                        return toolError("Weather lookup failed: " + e.getMessage());
                    }
                })
                .build();
    }

    // ------------------------------- helpers -------------------------------

    /** Shared HTTP client and JSON mapper -- create once, reuse for every call. */
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Minimal GET that returns the response body as a String. */
    private static String httpGet(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        return resp.body();
    }

    /** A recoverable, model-visible tool error. */
    private static CallToolResult toolError(String message) {
        return CallToolResult.builder()
                .content(List.of(new TextContent(message)))
                .isError(true)
                .build();
    }

    /** Translate Open-Meteo's WMO weather codes into plain words. */
    private static String describeWeather(int code) {
        return switch (code) {
            case 0 -> "clear sky";
            case 1, 2, 3 -> "partly cloudy";
            case 45, 48 -> "foggy";
            case 51, 53, 55, 56, 57 -> "drizzle";
            case 61, 63, 65, 66, 67 -> "rain";
            case 71, 73, 75, 77 -> "snow";
            case 80, 81, 82 -> "rain showers";
            case 85, 86 -> "snow showers";
            case 95, 96, 99 -> "thunderstorm";
            default -> "unknown conditions";
        };
    }

    private static double asDouble(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        return Double.parseDouble(String.valueOf(value));
    }

    private static String format(double d) {
        return (d == Math.floor(d) && !Double.isInfinite(d))
                ? String.valueOf((long) d)
                : String.valueOf(d);
    }

    private static void log(String msg) {
        System.err.println("[java-toolbox] " + msg);
    }
}
