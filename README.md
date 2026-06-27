# java-mcp-toolbox

A minimal, runnable **Model Context Protocol (MCP) server** in Java 25. It exposes three tools an AI client can call: `add`, `current_time`, and `reverse_text`. Use it as a starting point you can read end-to-end and extend.

Built against the official MCP Java SDK **2.0.0** (`io.modelcontextprotocol.sdk:mcp`), STDIO transport.

## What "MCP server" means here

An MCP server is just a program that speaks the MCP protocol. A client (Claude Desktop, an IDE, or the MCP Inspector) launches it and exchanges JSON-RPC messages with it. This project uses the **STDIO** transport: the client starts the JVM process and talks to it over standard input/output. You never write a socket or a main loop — the SDK reads each request, runs your tool handler, and writes the reply.

## Prerequisites

- JDK 17 or newer (the project targets 25; lower `maven.compiler.release` in `pom.xml` if you have 17 or 21)
- Maven 3.9+
- Optional: Node.js, to run the MCP Inspector for quick testing

## Build

```bash
mvn clean package
```

This produces a single runnable jar: `target/mcp-toolbox.jar`.

## Try it without any AI client (recommended first step)

The **MCP Inspector** is a small web UI that connects to your server and lets you list and call tools by hand:

```bash
npx @modelcontextprotocol/inspector java -jar target/mcp-toolbox.jar
```

It opens a browser tab. Pick the STDIO transport, connect, open the **Tools** tab, and call `add` with `{"a": 2, "b": 3}`. You should get `Sum = 5`. This is the fastest feedback loop while you learn.

## Connect it to Claude Desktop

Edit your `claude_desktop_config.json`:

- macOS: `~/Library/Application Support/Claude/claude_desktop_config.json`
- Windows: `%APPDATA%\Claude\claude_desktop_config.json`

Add the server (use the absolute path to your jar):

```json
{
  "mcpServers": {
    "java-toolbox": {
      "command": "java",
      "args": ["-jar", "/ABSOLUTE/PATH/TO/target/mcp-toolbox.jar"]
    }
  }
}
```

Restart Claude Desktop. The tools appear under the connectors/tools menu, and you can ask it to "reverse the text 'hello'" or "add 19 and 23".

## Project layout

```
java-mcp-toolbox/
├── pom.xml                 # dependencies + builds the runnable jar
├── README.md               # this file
├── LEARN.md                # concepts + step-by-step exercises to extend it
└── src/main/java/com/example/mcp/
    └── ToolboxServer.java   # the whole server, heavily commented
```

## The one rule that bites everyone

In a STDIO server, **never write to `System.out`** — stdout carries the JSON-RPC protocol, and a stray `println` corrupts it. Log to `System.err` instead (the code already does this).

## Where to go next

Open `LEARN.md` for the learning path and a set of exercises (add a new tool, call a web API, add a "resource", switch to the HTTP transport).
