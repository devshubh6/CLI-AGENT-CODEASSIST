# CLI Agents

Run a CLI coding agent (currently [OpenCode](https://opencode.ai)) **inside CodeAssist**, on an Android phone,
with a native Compose chat UI. No separate app, no bridge, no PC, no `adb`, no root.

The plugin opens a small Ubuntu userland with [PRoot](https://proot-me.github.io/), installs Node.js and OpenCode
into it, then talks to the agent over the [Agent Client Protocol (ACP)](https://agentclientprotocol.com/) using
JSON-RPC on the agent's stdin/stdout. The agent works on **the project that is open in CodeAssist**, which the
plugin bind-mounts at `/workspace`.

> This is a [CodeAssist](https://github.com/tyron12233/CodeAssist) plugin. It has no launcher icon of its own;
> everything happens in a **"CLI Agents"** tool window on the right side of the IDE.

## Features

- **Setup tab** — install the pieces one by one: Ubuntu → Node.js → OpenCode. Live install log in a built-in
  terminal, plus a Cancel button while an install runs.
- **Chat tab** — start OpenCode, then chat with it. The agent reads, writes and runs commands on your open
  project by itself.
- **Per-project chat history** — every chat is saved to disk and listed newest-first; reopen an old chat and
  OpenCode resumes its own session, so it still remembers the conversation.
- **Follows the project** — when you open another project in CodeAssist, the chat and the agent move there.
- **Rich messages** — streaming replies, collapsible "Thinking", tool-call chips with their status, fenced code
  blocks with a Copy button, and Copy for a single reply or the whole chat.
- **Permission prompts** — with *Ask before acting* on, OpenCode asks before editing files, running commands or
  fetching the web, and the chat shows Allow / Deny buttons.
- **Stop** — "Stop agent" kills the process; "Stop reply" cancels the current turn (`session/cancel`).
- **Maintenance** — repair a broken `apt`/`dpkg`, refresh state, re-download Ubuntu, or delete the Ubuntu rootfs.

## Requirements

- **arm64** Android phone (the bundled PRoot libraries are `arm64-v8a` only).
- **Android 8.0+** (`minSdk 26`).
- A CodeAssist build that supports plugins (`apiVersion = 4`, with private plugin storage and unpacked native
  libraries).
- Internet access on the phone for the Ubuntu download and the Node.js / OpenCode installs.

## How it works

```
CodeAssist process (plugin classloader)
  ├─ CliAgentsPlugin      engine facet: copies the host's data / native-library folders into PluginEnv
  ├─ CliAgentsUiPlugin    UI facet: contributes the "CLI Agents" tool window (Chat + Setup tabs)
  ├─ Setup                downloads and unpacks Ubuntu, installs Node.js / OpenCode with shell scripts
  ├─ Runner               runs commands inside the Ubuntu rootfs through PRoot
  ├─ AcpChat              speaks ACP to the agent (initialize → session/new | session/resume → session/prompt)
  ├─ History              saves each project's chats under <dataDir>/history/<project-key>/
  └─ AgentConfig          writes OpenCode's permission config for the "Ask before acting" switch
```

- **PRoot** ships inside the APK as native libraries in `src/main/jniLibs/arm64-v8a/`. `AndroidManifest.xml`
  sets `android:extractNativeLibs="true"` so the installer unpacks them and they can be executed.
- **Ubuntu rootfs**: `ubuntu-base-22.04-base-arm64.tar.gz` from `cdimage.ubuntu.com`, downloaded at runtime into
  the plugin's private data folder.
- **Project access**: PRoot runs inside CodeAssist's own process, so it can bind the open project folder as
  `/workspace` (`-b <projectPath>:/workspace`). Files the agent writes appear in the IDE by themselves.
- **ACP flow**: `initialize` → `session/new` (or `session/resume` for an old chat) → `session/prompt` per
  message. The agent streams `session/update` notifications (message chunks, thoughts, tool calls) and may send
  `session/request_permission`, which the chat answers with Allow / Deny.
- **Agents** run as `/usr/bin/bash -lc "exec <command>"` inside the rootfs:
  `opencode acp` for OpenCode.

## Build

This module is built by CodeAssist's own build system (`module.toml`), not a standalone Gradle wrapper.

- Build the APK: run the task `assemble:cli-agents:debug`
  → output at `cli-agents/build/outputs/apk/debug/cli-agents-debug.apk`.
- Run it without touching the main IDE: run the task `pluginSandbox:cli-agents:debug`
  ("Run plugin in sandbox").

Key build facts:

- Module `cli-agents`, package `com.shubh.cliagents`, `versionName 0.1.0`, `minSdk 26`, `compileSdk 36`.
- The CodeAssist SPI (`io.github.tyron12233:plugin-api` and `plugin-ui-api`, `3.4.0`) and Compose are
  **`compileOnly`** — the IDE provides them at runtime. Only `org.apache.commons:commons-compress:1.26.2` is a
  bundled dependency.
- No R8/minify: the IDE loads the entry points by class name.

## Install on the phone

1. Build `cli-agents-debug.apk` (see above).
2. Install that APK on the phone (tap it from the Download folder).
3. In CodeAssist: **Settings → Plugins → Installed → Allow** for *CLI Agents*.
4. Restart CodeAssist. The **"CLI Agents"** tool window appears on the right.

## First-time setup

Open the **Setup** tab and do the steps in order. The terminal opens by itself during an install.

1. **Ubuntu** → *Download* (~30 MB). Wait for "Ubuntu is ready".
2. **Node.js** → *Install* (installs Node.js 22 via NodeSource). This can take several minutes.
3. **OpenCode** → *Install*.

Then switch to the **Chat** tab, tap **OpenCode**, and start chatting.

If an install keeps failing, use **Maintenance → Repair**. **Re-download** and **Delete Ubuntu** remove
everything installed inside Ubuntu so you can start clean.

## Usage

- **Start the agent**: Chat tab → tap the **OpenCode** chip. When it says *Ready*, type a message.
- **The agent works on your open project** (cwd `/workspace`). Ask it to create, edit or explain files.
- **New chat** starts a fresh conversation; the old one stays in the history.
- **History** lists the open project's saved chats, newest first. Tap to reopen, tap the bin twice to delete.
- **Copy** copies one reply, a code block, or the whole transcript.
- **Ask before acting**: in Setup, keep *Ask before acting* on and OpenCode will prompt with Allow / Deny before
  it edits files or runs commands. Turn it off to let the agent run freely. The setting applies the next time
  you start OpenCode.

## Files

```
cli-agents/
  module.toml                         CodeAssist module definition (deps, SDK, manifest)
  src/main/AndroidManifest.xml        plugin discovery marker, extractNativeLibs=true, no launcher icon
  src/main/res/raw/codeassist_plugin.toml   plugin identity (id, apiVersion, entry points, capabilities)
  src/main/jniLibs/arm64-v8a/*.so     PRoot native libraries
  src/main/kotlin/com/shubh/cliagents/
    CliAgentsPlugin.kt                engine facet
    CliAgentsUiPlugin.kt              UI facet and panel (tabs, header, terminal toggle)
    Setup.kt / SetupScreen.kt         Ubuntu + Node.js + OpenCode install, maintenance
    Runner.kt                         PRoot command line, process I/O, Setup log
    AcpChat.kt                        ACP client and chat state
    ChatScreen.kt                     chat UI (bubbles, tools, permissions, input)
    History.kt / HistoryScreen.kt     saved chats per project
    AgentConfig.kt                    "Ask before acting" → OpenCode permission config
    Components.kt / Icons.kt          shared Compose widgets, colors and icons
    PluginEnv.kt / PluginInfoActivity.kt
```

Runtime data lives in the plugin's private data folder (`<dataDir>`): `ubuntu/` (the rootfs), `history/`
(saved chats), `proot-tmp/`, and `settings.properties` (e.g. the safety switch).

## Troubleshooting

- **"PRoot is missing from the plugin APK"** — the phone is not arm64.
- **"Ubuntu is not installed yet"** — finish step 1 in the Setup tab.
- **OpenCode chip says "Not installed"** — install Node.js and OpenCode in Setup.
- **An install fails** — open the terminal (top-right icon) and read the log; try **Repair** in Maintenance. If
  it is still broken, **Delete Ubuntu** and start over.
- **A path under `/data/...` shows up in a guest error** — a host environment variable leaked into the guest;
  `TMPDIR` is already forced to `/tmp`.
- **A long task dies in the background** — Android may kill CodeAssist's process, as there is no foreground
  service yet. Keep CodeAssist in the foreground during long tasks.

## Status / limitations

Working end to end on the phone: install, Ubuntu/Node.js/OpenCode setup, OpenCode chat over ACP, file creation in
the open project (files refresh by themselves), and short background runs.

Not yet proven on a phone: the permission prompts and "Stop reply" (compile-verified only), and very long
background runs. Gemini CLI and Freebuff are not wired (Gemini was removed; Freebuff has no ACP/headless mode).
arm64 only.
