# 🤖 LMStudio Minecraft AI Plugin

A Paper Minecraft server plugin that integrates with [LM Studio](https://lmstudio.ai/) to bring a locally-running AI assistant directly into your game chat — **fully offline, no API keys needed**.

---

## ✨ Features

- **Chat-triggered AI** — players type `@ai <question>` to query the AI
- **Live server context** — the AI receives every online player's health, hunger, inventory, armor, position, biome, XP, potion effects, and stats in real-time
- **Command execution** — the AI can include `[CMD:/command]` in its reply to run actual server commands (give items, teleport, change weather, etc.)
- **Fully local** — all inference runs through LM Studio on your machine; nothing leaves your network

---

## 🚀 Quick Start

### Prerequisites

| Requirement | Version |
|---|---|
| Java (JDK) | 21+ |
| Paper MC | 1.20.4+ |
| LM Studio | Any recent version |

### 1. Download / Build the plugin

```powershell
# From the LMStudioChatPlugin directory
.\build.ps1
```

This script automatically downloads a portable Maven if you don't have it, compiles the plugin, and copies the JAR to `plugins/`.

### 2. Configure

The plugin generates `plugins/LMStudioChatPlugin/config.yml` on first run. Edit it:

```yaml
lmstudio:
  url: "http://127.0.0.1:1234/v1/chat/completions"  # LM Studio API endpoint
  model: "qwen2.5-7b-instruct"                        # Model loaded in LM Studio

assistant:
  trigger: "@ai"           # Chat prefix to invoke the AI
  system_prompt: "..."     # Customize the AI's persona and behavior
```

### 3. Start the server

```bat
start.bat
```

Make sure LM Studio is running with a model loaded and the local API server enabled.

---

## 💬 Usage

In-game, just prefix your message with `@ai`:

```
@ai how do I craft a diamond sword?
@ai give me 64 diamonds
@ai what's the weather like in my world?
@ai teleport me to spawn
```

The AI will respond in chat and can optionally execute commands on your behalf.

---

## ⚙️ Server Setup

Copy `server.properties.example` to `server.properties` and customize it. Key settings:

| Property | Default | Notes |
|---|---|---|
| `online-mode` | `false` | Set to `true` for a public server with Mojang auth |
| `max-players` | `20` | Maximum concurrent players |
| `difficulty` | `easy` | Game difficulty |
| `management-server-secret` | *(generate one)* | Keep this private! |

---

## 🔒 Security Notes

- The AI can execute **any** server command as console. Be careful with `system_prompt` to scope what it's allowed to do, or restrict commands in `commands.yml`.
- Keep `server.properties` out of version control (it's in `.gitignore`) — it contains your `management-server-secret`.
- `ops.json` is also excluded — it contains player UUIDs.

---

## 📁 Project Structure

```
crakedserver/
├── LMStudioChatPlugin/          # Plugin source
│   ├── src/main/java/...        # Java source files
│   │   ├── ChatListener.java    # Handles chat events & AI triggering
│   │   ├── LMStudioClient.java  # HTTP client for LM Studio API
│   │   └── LMStudioChatPlugin.java  # Bukkit plugin entry point
│   ├── src/main/resources/
│   │   ├── plugin.yml           # Bukkit plugin metadata
│   │   └── config.yml           # Default configuration
│   ├── pom.xml                  # Maven build config
│   └── build.ps1                # One-click build script (Windows)
├── server.properties.example    # Sanitized server config template
├── start.bat                    # Server launch script
└── .gitignore
```

---

## 🛠️ Development

### Building manually

```powershell
cd LMStudioChatPlugin
.\build.ps1
```

### Architecture

1. `ChatListener.onPlayerChat()` — intercepts `AsyncChatEvent`, checks for trigger prefix
2. `buildPlayerContext()` — gathers all live player data on the main thread
3. `LMStudioClient.sendPrompt()` — sends enriched prompt to LM Studio via HTTP
4. Response parsed → `[CMD:/...]` tags extracted and dispatched as console commands
5. Remaining text broadcast to all players

---

## 📄 License

MIT — do whatever you want with it.
