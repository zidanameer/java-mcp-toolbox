# Learn MCP by building (Java)

A path from "what is this" to "I can build my own server." Each step builds on the last. Do them in order; run the MCP Inspector after every change so you see the effect immediately.

## Part 1 — The mental model (read once)

MCP standardises how an AI app (the **host/client**) talks to external capabilities (your **server**). A server can offer three things:

- **Tools** — functions the model can call (e.g. `add`, `send_email`). This is what you'll use 90% of the time.
- **Resources** — read-only data the client can fetch (files, records) addressed by a URI.
- **Prompts** — reusable prompt templates the user can invoke.

Messages travel as **JSON-RPC** over a **transport**. Two transports matter:

- **STDIO** — the client launches your process and talks over stdin/stdout. Best for local tools. This project uses it.
- **Streamable HTTP** — your server runs as a web service the client connects to. Best for remote/shared servers.

The lifecycle: client connects → `initialize` handshake (capabilities are exchanged) → client calls `tools/list` to discover tools → client calls `tools/call` to run one. The SDK handles all of this; you only write the tool handlers.

## Part 2 — Read the starter (30 minutes)

Open `src/main/java/com/example/mcp/ToolboxServer.java` and trace these four moves:

1. **Transport** — `new StdioServerTransportProvider(...)`.
2. **Server + capabilities** — `McpServer.sync(transport).serverInfo(...).capabilities(...)`.
3. **A tool** — a `Tool` (name + description + JSON-Schema for its arguments) plus a `callHandler` that receives the arguments and returns a `CallToolResult`.
4. **Stay alive** — STDIO runs on background threads, so `main` just blocks.

Then build and poke it with the Inspector (see README). Call all three tools. Try `reverse_text` with no argument and watch the tool-level error come back.

## Part 3 — Exercises (do these in order)

### Exercise 1 — Add a `multiply` tool
Copy `addTool()`, rename to `multiplyTool()`, change the math and description, and register it in the `.tools(...)` list. Rebuild, confirm it shows up in the Inspector. Goal: internalise the tool-definition shape.

### Exercise 2 — A tool with an optional argument
Make a `greet` tool: required `name` (string), optional `formal` (boolean). Return `"Hello, NAME"` or `"Good day, NAME"`. Goal: learn that anything not in the schema's `required` list is optional, and you must handle `null`.

### Exercise 3 — Validate and return a tool error
Add a `divide` tool. If the divisor is `0`, return a `CallToolResult` with `.isError(true)` and a helpful message instead of throwing. Goal: understand the two error tiers — recoverable **tool errors** (`isError(true)`, the model can retry) vs. unexpected exceptions (become protocol errors). Use tool errors for bad input.

### Exercise 4 — Call a real web API
Add a `weather` tool that takes a `city`, calls a public API with Java's built-in `java.net.http.HttpClient`, and returns a one-line summary. Goal: this is the real value of MCP — wrapping an external system as a tool. Keep the handler small; parse only the fields you need.

### Exercise 5 — Expose a Resource
Register a resource (e.g. `notes://today`) that returns the contents of a local text file. Enable `.resources(...)` in capabilities. Goal: see the difference between a tool (an action the model calls) and a resource (data the client reads).

### Exercise 6 — Switch transport to HTTP
Swap the STDIO transport for `HttpServletStreamableServerTransportProvider` and run it inside a tiny servlet container (or a Spring Boot app via the Spring AI MCP server starter). Goal: understand how the same tools become a remote server. Note: once on HTTP you *can* log to stdout again — the stdout rule is STDIO-only.

## Part 4 — Reference

- MCP concept docs: https://modelcontextprotocol.io/docs
- Build a server (multi-language guide): https://modelcontextprotocol.io/docs/develop/build-server
- Java SDK — server guide: https://java.sdk.modelcontextprotocol.io/latest/server/
- Java SDK — quickstart/dependencies: https://java.sdk.modelcontextprotocol.io/latest/quickstart/
- Java SDK source + examples: https://github.com/modelcontextprotocol/java-sdk
- Spring AI MCP (annotations, Boot starters, security): https://docs.spring.io/spring-ai/reference/api/mcp/mcp-overview.html

## A good habit

After each exercise, ask Claude Desktop (with this server connected) to use the new tool in a real sentence. Watching the model *choose* your tool from its description teaches you to write better tool names and descriptions — which is most of what makes an MCP server good.
