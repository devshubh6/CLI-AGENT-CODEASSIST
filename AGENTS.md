# AGENTS.md — CLI Agents plugin for CodeAssist

Read this whole file before you touch anything. It exists so that an AI agent does not guess.

## 1. What this project is

A **CodeAssist plugin** (module `cli-agents`, package `com.shubh.cliagents`) that runs CLI coding agents
(Gemini CLI, OpenCode; later Freebuff) **inside CodeAssist**, with a custom Compose chat UI, on an Android phone.

The user is Shubham. He builds everything **on his phone: no PC, no adb, no shell**. He writes in Hinglish
(Hindi in Latin letters). Answer in the same style: short, simple, friendly. He often sends screenshots
and logs; read them carefully, they are the only ground truth about what happens on his phone.

### Target behaviour (what the user asked for)

1. Install the plugin APK, restart CodeAssist.
2. A **"CLI Agents" tool window** appears inside CodeAssist.
3. Same panel: a **Setup** tab (download Ubuntu, install Node.js, Gemini CLI, OpenCode) and a **Chat** tab.
4. No separate app, no bridge, no server. Everything lives in this one plugin.
5. The agent works on the **project open in CodeAssist** (bind-mounted at `/workspace`).

## 2. Rules for any AI agent working here (anti-hallucination)

1. **Never invent an API, class, method, flag or file path.** If you have not seen it in this file, in the
   code, in a compiler result or in an official doc, say "I do not know" and check (read the file, run
   `get_diagnostics`, build, or ask the user for a screenshot).
2. **"Builds" is not "works".** `assemble:cli-agents:debug` succeeding only proves it compiles. Only the
   user's phone proves behaviour. Always say which one you mean. Section 6 lists what is really verified.
3. **Re-read a file right before you edit it.** Other people and other AI agents have already changed these
   files (for example permission fixes in `Setup.kt` and `Runner.kt`). Keep their fixes. Never overwrite a
   file from memory.
4. **Prefer small, scoped edits** (`edit_file`) over rewriting a whole file. Do not rename, move or delete
   working code. Do not touch the user's other projects.
5. **Read the user's log first.** When something fails, ask for the Setup tab log (screenshot or text) and
   fix the exact error shown. Do not guess a cause and change five things.
6. **After every edit run `get_diagnostics`, then build.** Report the build result honestly, including
   warnings you saw.
7. **Do not add features the user did not ask for.** Do not add servers, bridges or extra apps.
8. If a tool call fails because the connector does not respond, stop retrying. Tell the user (see section 9).

## 3. Architecture

```
CodeAssist process (plugin classloader)
  ├─ Engine facet  CliAgentsPlugin   (dev.ide.plugin.Plugin)      reads dirs from the host
  ├─ UI facet      CliAgentsUiPlugin (dev.ide.plugin.ui.UiPlugin) Compose tool window, tabs Chat + Setup
  ├─ Runner        runs commands in an Ubuntu rootfs through PRoot (no root needed)
  ├─ Setup         downloads/unpacks Ubuntu, installs Node.js / Gemini CLI / OpenCode with shell scripts
  └─ AcpChat       talks to the agent with ACP (JSON-RPC, one JSON per line, over stdin/stdout)
```

- **PRoot** ships inside the APK as native libraries `src/main/jniLibs/arm64-v8a`: `libproot.so`,
  `libproot-loader.so`, `libtalloc2.so`, `libandroid-selinux.so`, `libandroid-shmem.so`, `libpcre2-8.so`.
  `AndroidManifest.xml` has `android:extractNativeLibs="true"` so they are unpacked and runnable.
  arm64 only.
- **Ubuntu rootfs**: `ubuntu-base-22.04-base-arm64.tar.gz` from cdimage.ubuntu.com, downloaded at runtime to
  `PluginEnv.dataDir/ubuntu` (`dataDir` = `PluginRegistration.privateDataDir`, which can hold symlinks).
- **Agents** are started as `/usr/bin/bash -lc "exec <command>"` inside the rootfs:
  - Gemini CLI: `gemini --experimental-acp`
  - OpenCode: `opencode acp`
  - Freebuff has no ACP/headless mode (interactive TUI only), so it is **not** wired.
- **ACP flow**: `initialize` → `session/new` (→ `authenticate` if the agent asks) → `session/prompt` per user
  message. The agent streams `session/update` (message/thought chunks, tool calls) and may send
  `session/request_permission`. We advertise no fs/terminal capabilities, so the agent edits files itself.
- **Project access**: PRoot runs inside CodeAssist's own process, so it can bind the open project folder
  (`Android/data/com.tyron.code/...`) as `/workspace` (`-b <projectPath>:/workspace`).
- **Gemini login**: the OAuth browser flow cannot open here. The user stores a Gemini API key in the Setup tab
  (saved in `settings.properties` in `dataDir`); it is passed as env `GEMINI_API_KEY`.

## 4. Files (`cli-agents/src/main/...`)

| File | Role |
|---|---|
| `AndroidManifest.xml` | Discovery marker activity (action `dev.ide.codeassist.action.PLUGIN`), `extractNativeLibs=true`, no launcher icon |
| `res/raw/codeassist_plugin.toml` | Plugin identity: id `com.shubh.cliagents`, `apiVersion = 4`, entryPoints, uiEntryPoints, capabilities |
| `kotlin/com/shubh/cliagents/PluginInfoActivity.kt` | Marker activity, calls `finish()` immediately |
| `.../CliAgentsPlugin.kt` | Engine facet: puts `privateDataDir` and `nativeLibraryDir` into `PluginEnv` |
| `.../PluginEnv.kt` | `dataDir`, `nativeDir`, `rootfsDir`, tiny settings file (Gemini key) |
| `.../Runner.kt` | Builds the PRoot command line and env, starts the process, `ProcessListener`, `RunHandle`, Setup log |
| `.../Setup.kt` | Download + unpack Ubuntu, permission fixes (`fixPermissions`), install scripts, repair, delete rootfs |
| `.../AcpChat.kt` | ACP client and chat state. The chat belongs to a project: `onProjectChanged` moves the running agent to the project open in the IDE; `newChat`; permission requests with the command detail |
| `.../History.kt` | Saves each project's chat to `<dataDir>/history/<sha1-of-path>.json` (system notes are not saved); `contextFor` builds the short summary sent with the first message of a restored chat (the agent itself has no memory of old sessions) |
| `.../AgentConfig.kt` | "Ask before editing files or running commands" switch (default ON). Writes the `permission` block (`edit`, `bash`, `webfetch` = `ask`) into OpenCode's global config `<rootfs>/root/.config/opencode/opencode.json`; leaves a `permission` block the user wrote himself alone |
| `.../CliAgentsUiPlugin.kt` | UI facet: tool window, Chat tab, Setup tab |
| `.../Swarm.kt` | "Agents" team: `SwarmAgent` (own OpenCode process + ACP session, allows permission asks itself) and `Swarm` (Architect plans → 5 helpers UI/Backend/Data/Research & Assets/Integration work in parallel → Verifier runs `sh /logs/build.sh` → errors go back to helpers, max 3 rounds → Architect summary into the chat). Notes between agents live in `/logs/swarm/`. Built, NOT yet tried on the phone |
| `.../SwarmScreen.kt` | The Agents page: goal box, live cards per agent, build result, summary. Opened from the button next to Plan / Build (drag the message bar up) |
| `jniLibs/arm64-v8a/*.so` | PRoot libraries (copied from a working app) |

## 5. Plugin rules (do not break)

- SPI libraries (`io.github.tyron12233:plugin-api` and `plugin-ui-api`, version **3.4.0**) and Compose are
  **`compileOnly`**: the IDE provides them at runtime. Compose pins that compile: `runtime`, `foundation`,
  `ui` **1.11.2**, `material3` **1.4.0**. Only `commons-compress 1.26.2` is a normal dependency (it is bundled).
- No R8/minify: the IDE loads the entry points by class name.
- minSdk 26. Do not use `Path.of`, `Files.readString`, `Files.writeString`, `Stream.toList()` (they compile and
  then crash at run time). `java.nio.file.Paths.get` and `Files.createSymbolicLink` are fine.
- The plugin has no `Context` of its own: no `R` resources, drawables or `stringResource`. Text is Kotlin.
- Network, file and process work must **not** run on the UI thread.
- The plugin runs inside the IDE's process with the IDE's permissions. It is not sandboxed.
- APIs that are confirmed to compile with SPI 3.4.0:
  - `Plugin.register(reg: PluginRegistration)`; `reg.logger(tag).info(..)` and `.warn(..)`;
    `reg.privateDataDir`; `reg.nativeLibraryDir` (nullable).
  - `UiPlugin { val id; fun contribute(ui: UiRegistration) }`;
    `ui.toolWindow(ToolWindow(id, title, iconId, anchor) { ctx -> ... })`; `ToolWindowAnchor.RIGHT`;
    `UiContext.projectPath`, `UiContext.activeFilePath`.
  - Anything else: look it up in the docs or compile it before you rely on it.

## 6. What is verified, what is not

**Verified on the user's phone (from his screenshots/logs):**
- The plugin loads in "Run plugin in sandbox" **and in the real CodeAssist** (green "AI link on" bar): the
  "CLI Agents" tool window shows Chat and Setup tabs.
- Downloading and unpacking Ubuntu works ("Ubuntu is ready").
- PRoot starts and runs bash inside the rootfs (after the permission fixes in `Setup.fixPermissions`).
- Network works inside it, and `apt-get`/`dpkg` install packages (after `--link2symlink`, `TMPDIR=/tmp`).
- **OpenCode is installed and works over ACP in the Chat tab**: "Start OpenCode" → "Session ready in
  /workspace" → the user sent "hyy" → the agent streamed a "Thinking" part and an "Agent" reply in Hinglish.
  So PRoot, Node, `opencode acp`, `initialize`/`session/new`/`session/prompt` and `session/update` chunks
  all work end to end. The Chat tab shows the open project path and the agent runs with cwd `/workspace`.
  The agent's reply matched the instructions in this `AGENTS.md`, so it appears to read it from `/workspace`.
- **An agent can create files in the open project**: the user asked OpenCode to create `test.txt` containing
  "Hello". OpenCode ran `ls`, a write tool and `cat` inside `/workspace` (all "completed"), replied "Ban diya",
  and `test.txt` showed up in CodeAssist's project tree at the project root and opened in the editor with
  "Hello". No permission prompt appeared for these tool calls, so OpenCode did not send
  `session/request_permission` here.

- **Background**: with OpenCode working on a long task (a bakery `bakery.html` page) the user sent CodeAssist to
  the background and the agent kept running and finished. (There is still no foreground service; this was a
  short test, so a very long background stay is not proven.)
- **Files appear in the IDE by themselves**: no manual refresh was needed.
- **No permission prompts**: OpenCode and Gemini ran their tools without asking; the user was never asked.
  So agents currently have free access to the project folder (and to the Ubuntu rootfs).
- **Gemini CLI works too**: installed from the Setup tab (npm took about 9 minutes, `gemini --version` printed
  0.72.0, one harmless `@github/keytar` deprecation warning). "Start Gemini" opened a session in `/workspace`
  and answered "hyyy" ("Hello! How can I help you today?"). A Gemini API key was needed for sign-in.

**Verified to compile only (built, not yet tried on the phone):**
- The permission prompt UI (`session/request_permission`) and "Stop reply" (`session/cancel`).
- The "Ask before editing files or running commands" switch and the OpenCode config it writes. The `permission`
  format comes from OpenCode's docs (opencode.ai/docs/permissions: `"edit": "ask"`, `"bash": "ask"`), but that
  OpenCode really reads `~/.config/opencode/opencode.json` inside this Ubuntu and really asks over ACP is **not
  confirmed**. If OpenCode still runs tools without asking, check that file first. Gemini CLI: not configured by
  the plugin; whether it asks is unknown.
- Chat saved per project and restored; the chat and agent following the project open in the IDE (the panel polls
  `ctx.projectPath` every 2 s because it is unknown whether the host pushes changes); "New chat"; collapsed
  "Thinking"; Copy buttons; auto-scroll; the install timer and Cancel button.

**Not verified (treat as unknown):** a very long stay in the background (the Android process may be killed, there
is no foreground service); Freebuff; resuming an old chat after restarting the IDE (not implemented).

## 7. Problems already hit and their fixes (do not re-learn them)

| Symptom in the Setup log | Cause | Fix in the code |
|---|---|---|
| `proot error: execve("/usr/bin/bash"): Permission denied` | Extracted files lost their execute bit; `File.setExecutable` is unreliable on Android | Use `android.system.Os.chmod` (see `Setup.extract` / `fixPermissions`); `Runner` re-applies it before each start |
| `dpkg: error: error creating new backup file '/var/lib/dpkg/status-old': Permission denied` | dpkg makes a **hard link**; Android forbids hard links in app storage | PRoot flag `--link2symlink` (first arg after the proot path, in `Runner.start`) |
| `proot error: can't chmod .../proot-tmp/proot-...: No such file` | Follow-up noise after another PRoot error | Ignore it; fix the first error |
| apt tries to drop to user `_apt` | No such user switching in PRoot | `APT::Sandbox::User "root";` in `etc/apt/apt.conf.d/99proot` |
| No DNS | `resolv.conf` empty in ubuntu-base | `Setup.configure` writes `nameserver 8.8.8.8` |
| `E: Sub-process /usr/bin/dpkg returned an error code (1)` with **no dpkg message** (after `--link2symlink` was added, the `status-old` error was gone) | dpkg output was swallowed by apt's pty | Install scripts set `Dpkg::Use-Pty "0"` and `force-unsafe-io`, and on failure print the last lines of `/var/log/apt/term.log` and `/var/log/dpkg.log` (`Setup.aptPreamble`). With that, dpkg completed 41 of 42 packages |
| `mktemp: failed to create file via template '/data/user/0/com.tyron.code/cache/ca-certificates.tmp.XXXXXX'` → `ca-certificates` fails to configure | Android sets `TMPDIR` to the IDE's cache folder, which does not exist inside the rootfs. **Every host environment variable leaks into the guest** | `Runner.start` sets `TMPDIR=/tmp` (and the install preamble exports it). Other leaked host vars may cause similar errors: when a path under `/data/...` shows up in a guest error, suspect this |

If the log shows an error that is not in this table, do **not** assume. Quote it to the user and diagnose it.

## 8. Build, install and test (what the user does)

- Build: `run_task` id `assemble:cli-agents:debug` → `cli-agents/build/outputs/apk/debug/cli-agents-debug.apk`.
- Test without touching the real IDE: `run_task` id `pluginSandbox:cli-agents:debug` ("Run plugin in sandbox").
- Real install: the APK is copied to `/storage/emulated/0/Download/cli-agents-debug.apk`; the user taps it,
  then in CodeAssist: Settings → Plugins → Installed → Allow, then restart CodeAssist.
- Order in the Setup tab: Download Ubuntu → Install Node.js → Install Gemini CLI → (OpenCode) → save Gemini
  API key → Chat tab → Gemini.

## 9. Working with the Shubh connector (the tools you have)

- You have **no shell**. The tools act on the project open in CodeAssist. Start with `project_overview`.
- Useful: `read_file`, `edit_file`, `write_file`, `create_file`, `delete_path`, `get_diagnostics`,
  `list_tasks`, `run_task`, `task_status`, `search_dependency`, `add_dependency`, `run_program`,
  `create_module`, `remove_module`, `reload_project`. Tool names come as `mcp__Shubh__...`; if a tool is
  missing, call `tool_search` with its name. After the user re-adds the connector, the tool prefix can change.
- Builds can take longer than 90 seconds and then return a job id: poll with `task_status`.
- **Copying files** (no copy tool exists): create a throw-away `java-lib` module, write a `Main.java` that
  copies with `java.io`, `run_program` it, then `remove_module` and `delete_path` the module folder. This
  worked for the PRoot libraries and for copying the APK to `Download`.
- The connector stops answering when CodeAssist goes to the background, or after "Make a new link" in
  CodeAssist (then the Claude connector must be deleted and added again with the new link). If calls fail,
  stop retrying and tell the user to open CodeAssist with this project and keep it on screen.
- `module.toml` is owned by CodeAssist; after hand edits call `reload_project`. There is no `build.gradle`.

## 10. Next steps (only if the user asks)

Done and confirmed on the phone: install, Setup, OpenCode chat, Gemini chat, file creation, automatic file
refresh, short background run. Candidates the user may pick (ask which; do not start on your own):

1. (Built, untested) Ask before running commands / editing files, better chat UI, chat history per project,
   chat following the open project. Wait for the user's test results before changing them.
2. A real foreground service so long runs survive the IDE in the background (a plugin has no `Context`;
   check the docs for a host API first).
3. Freebuff (needs ACP or a headless mode first).
4. README and a release APK to share the plugin.
5. Ideas not started: "install everything" one-tap button, Gemini approval mode, markdown rendering in chat.
