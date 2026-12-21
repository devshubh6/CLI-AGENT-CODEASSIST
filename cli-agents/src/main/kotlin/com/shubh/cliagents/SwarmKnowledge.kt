package com.shubh.cliagents

import java.io.File

/**
 * What the team of agents has to know to build apps that look good and compile, as files in /logs/swarm/knowledge/.
 * Each agent is told to read only the files that matter for its job (a short prompt works better than one huge prompt).
 * Written again at the start of every team run, so changing a text here changes the next run.
 * Raw strings: a dollar sign has to be written as ${'$'}{'$'}.
 */
internal object SwarmKnowledge {
    fun write(dir: File) {
        dir.mkdirs()
        for ((name, text) in files) File(dir, name).writeText(text.trim() + "\n", Charsets.UTF_8)
    }

    val files: Map<String, String> by lazy {
        mapOf(
            "DESIGN.md" to DESIGN,
            "ANDROID_RULES.md" to RULES,
            "QUALITY.md" to QUALITY,
            "DOWNLOADING.md" to DOWNLOADING,
            "3D.md" to THREE_D,
        )
    }

    private val DESIGN = """
# DESIGN: how to make an Android app look professional (read before you write any UI)

You cannot see the screen. So do not guess pixels: build a small DESIGN SYSTEM first, then only use it. Screens that use shared tokens and components look consistent and rarely have layout bugs.

## 1. Pick one look (the Architect writes it into PLAN.md, "Design direction")
One palette, one typeface, one corner radius, one icon style. Never the default purple/blue with white text. Ready palettes (background / surface / primary / accent / text):
- Dark game, gold and sand: #14110F / #221C17 / #D9A441 / #C8553D / #F2E8D5
- Dark sci-fi, neon: #0B0F1A / #141B2D / #00E5FF / #FF3D81 / #E6F1FF
- Calm light, productivity: #F7F8FA / #FFFFFF / #3D5AFE / #FFB300 / #1B1F27
- Warm light, food and lifestyle: #FFF8F0 / #FFFFFF / #E85D04 / #2A9D8F / #2B2118
- Fresh, health and nature: #F3FAF5 / #FFFFFF / #2E9E5B / #F2A541 / #16261C
- Bold, kids and casual games: #FFF4E0 / #FFFFFF / #FF6B6B / #4D96FF / #2D2A32
- Fintech, serious: #0F172A / #1E293B / #22C55E / #38BDF8 / #F1F5F9
Define BOTH a light and a dark variant unless the goal is a dark-only game. Error colour #D64545 (light) / #FF6B6B (dark). Text on a coloured surface needs contrast 4.5:1 or better.

## 2. Tokens (one file each, nothing hard-coded anywhere else)
- Colours: background, surface, surfaceVariant, primary, onPrimary, accent, textPrimary, textSecondary (60 percent), outline, error, success.
- Spacing scale: 4, 8, 12, 16, 24, 32, 48 dp. Screen margin 16 dp (24 dp on tablets). Space between sections 24 dp, inside a card 16 dp.
- Type scale: display 32/40 bold, headline 24/32 semibold, title 18/24 semibold, body 16/24 regular, bodySmall 14/20, label 12/16 medium. Use sp. At most two font weights per screen, one typeface family.
- Shapes: radius 12 dp for cards and inputs, 20 dp for buttons or fully round pills, 28 dp for bottom sheets and dialogs.
- Elevation: flat surfaces with a 1 dp outline or a soft 2-4 dp shadow. Do not stack heavy shadows.
- Motion: 150-300 ms, ease-in-out. Press feedback: ripple or scale to 0.96. Screen change: fade or short slide. Never a long animation that blocks input.
- Icons: 24 dp, one style (outlined or filled, not both). Touch targets at least 48 x 48 dp.

## 3. Reusable components (build these first; screens only compose them)
AppButton (primary filled, secondary outlined, text), AppIconButton, AppCard, AppTopBar, AppTextField, SectionHeader, ListItem (leading icon or image, title, subtitle, trailing), Chip, Badge, ProgressBar, EmptyState (icon, title, hint, action), LoadingState, ErrorState (message, Retry), Dialog, BottomSheet, ConfirmDialog. Each has pressed, disabled and focused states.

## 4. Layout rules
- One primary action per screen. Hierarchy: a clear title, a short supporting line, then content. Left-align text; centre only short titles, empty states and game menus.
- Group with space, not with lines. Align everything to the 4 dp grid. Same margins on every screen.
- Lists: rows 56-72 dp high, image thumbnails with a fixed aspect ratio, rounded corners, a placeholder while loading.
- Long text: at most about 60 characters per line, line height 1.4-1.5.
- Bottom navigation: 3 to 5 items. Floating action button only for the one main create action.
- Respect system bars and cutouts: edge-to-edge with insets padding. Test mentally in portrait and landscape; wide screens get a max content width.
- Dark theme: use surface colours (not pure black, not pure white), reduce saturation.

## 5. Every screen has all its states
Loading (skeleton or progress), empty (friendly text and one action), error (what happened, Retry), offline, content. Buttons: normal, pressed, disabled. Inputs: focused, error with message. Never leave a blank screen or a raw exception text.

## 6. Screens a complete app has
Splash (logo, 1 s at most), onboarding (at most 3 pages, skippable), main or home, detail, search or filter if there are lists, settings (toggles, about, version), about or help. Real texts, never lorem ipsum, never "TODO".

## 7. Games (extra)
- Landscape fixed in the manifest, keep screen on, immersive mode, safe-area margins for the HUD.
- Main menu: logo or title art, Play (big), Continue, Levels, Settings, Quit. Level select: grid, locked/unlocked/stars states. HUD: health, score, pause at the screen edges, 48 dp or bigger buttons in the thumb zones (move left, actions right), semi-transparent so the game stays visible.
- Pause menu (Resume, Restart, Menu), game over and win screens (score, stars, Retry, Next), loading screen, tutorial overlay on first play, settings (music, sound effects, haptics, control size).
- Readable fonts over busy backgrounds: add a dark scrim or outline. Juice: small screen shake, particles, sound and haptic on hits, pickups and button presses.

## 8. Anti-patterns (the reasons AI apps look amateur)
Default Material blue/purple everywhere; all text the same size; cramped or random spacing; unstyled system buttons; everything centred; emoji used as icons; stretched or blurry images; different corner radii on every screen; hard-coded colours or sizes inside screens; walls of text; no empty or error states; screens with no way back; tiny touch targets.

## 9. How to apply it
Compose project: Theme.kt (ColorScheme light and dark, Typography, Shapes), Dimens.kt (object with the spacing constants), components in ui/components/. Views project: res/values/colors.xml, themes.xml (Material3 DayNight parent), styles for the button/card/text appearances, dimens.xml; custom views or styles for the components. Use the Material3 library that is already in module.toml. If it is missing, ask the Integration agent's file (module.toml) to include it. A launcher icon is a must: an adaptive vector icon in the palette (ic_launcher_foreground.xml plus a background colour).
""".trimIndent()

    private val RULES = """
# ANDROID RULES: avoid the errors that break the build (read before you write code)

## The build system
- The project is built by CodeAssist, not by Gradle. Dependencies live in module.toml as Maven coordinates (group:name:version). A version must really exist (check repo1.maven.org or maven.google.com). Open the module.toml first and use only what is in it; if you need a library add the coordinate there, nothing else.
- Not available: kapt, ksp, annotation processors, Room, Hilt, Dagger, Data Binding, Safe Args, the Navigation Gradle plugin, buildSrc. Use plain code: manual dependency creation, SQLiteOpenHelper or JSON files or SharedPreferences, Compose Navigation or Fragment transactions or Intents.
- Use the UI technology the project already has (Compose or XML views). Do not mix in a second one without a reason.

## Names and files
- The package line must match the folder. One top-level public class per file, file name = class name. No two classes with the same name in one package.
- Resource names: lowercase letters, digits and underscores only, they must not start with a digit. Reference with R.id.x, R.drawable.x, R.string.x and import the module's R class (namespace from module.toml).
- Every Activity, Service, Receiver and Application class is declared in AndroidManifest.xml with the right full name. A component with an intent-filter needs android:exported. Permissions you use are declared (INTERNET, VIBRATE, WAKE_LOCK ...). http (not https) needs usesCleartextTraffic.
- Themes and styles that you reference must exist. Drawables you reference must exist. Strings used in code or layout must exist in strings.xml.

## Kotlin and Compose
- A function you call must exist with that exact signature: read the file where it is defined, do not remember it. Same for constructors and enum entries.
- when over an enum or sealed class must be exhaustive. No !! on values that can be null: use ?., ?: or checks. Smart cast does not work on a var property: copy it to a val first.
- Coroutines, ViewModel, lifecycle-runtime, Compose, Material3 and every other library must be in module.toml before you import it (viewModelScope needs lifecycle-viewmodel-ktx, lifecycleScope needs lifecycle-runtime-ktx).
- Compose: @Composable functions are called only from composables. No side effects in composition: use LaunchedEffect, DisposableEffect, remember, rememberSaveable. Hoist state. Give lazy list items a stable key. Do not read mutable state in a place that never recomposes.
- Network, files and database never on the main thread (NetworkOnMainThreadException): use a coroutine on Dispatchers.IO or a thread.
- Keep files small (under about 400 lines) and functions short. Several small files are easier to fix than one big one. Never rewrite a whole file to change a few lines: edit the lines.

## Check as you go
After you create or change code files, wait a few seconds and run: sh /logs/check.sh
It prints the errors the IDE's code checker sees right now. Fix the ones in your files before you finish. An empty list is a good sign, not a proof: the engine builds the whole app after your wave and sends you the real compiler errors for the files you wrote.
""".trimIndent()

    private val QUALITY = """
# QUALITY: the bug-hunt checklist (read the code with this list, file by file)

## Does it really work (most common failures first)
- Every screen is reachable from the main flow and has a way back. Every button, menu item and list item does something real. No empty click handlers, no TODO, no stub that returns a constant.
- The entry point is right: the launcher activity in the manifest, the first screen shows real content, the app does not crash on start.
- Every feature in /logs/swarm/CHECKLIST.md exists in the code and is wired to the screen.
- Data flows: what the Data layer saves is what the screen reads; IDs, keys and file names match on both sides; seed data exists so the first launch is not empty.
- Navigation arguments are passed and read with the same key and type.

## Crashes
- Null and empty cases: empty list, missing key, first launch, no network, parse failure. Division by zero. Index out of range. Wrong cast.
- Threads: network and disk work off the main thread; UI updated on the main thread. No shared mutable state without a lock or a single thread.
- Lifecycle: no work after the screen is gone (cancel coroutines, remove listeners), no Activity or Context stored in a static or singleton, state survives rotation and process death where it matters.
- Resources: release MediaPlayer, SoundPool, Camera, cursors, streams and bitmaps; do not decode huge images at full size.

## Games
- The game loop uses delta time (never fixed per-frame movement), is paused on onPause and resumed on onResume, and stops its thread. Input works with multi-touch. Collision, win and lose conditions are all reachable. The score, lives and level progress are saved. Restart really resets all state (no leftovers from the last run).
- Frame rate: no allocations in the update loop (reuse objects), no loading assets inside the loop.

## UI
- Every colour, size and text comes from the theme, dimens and strings. Touch targets at least 48 dp. Text does not overflow or clip (maxLines, ellipsis, wrapping). Loading, empty and error states exist. Dark theme looks right.

## Build hygiene
- No unused or duplicate files, no leftover test code, no secrets in the code. Dependencies in module.toml are all used and have the right versions.

How to report: list each bug as `file:line - what is wrong - how you fixed it`. Fix with the smallest edit. Do not refactor working code.
""".trimIndent()

    private val DOWNLOADING = """
# DOWNLOADING: how to do it so it does not fail
You may download what the job needs from the internet (assets, files, packs, fonts, models, sounds, data) into the project.
1. Work in a temporary folder, never in the project: `mkdir -p /tmp/swarm-dl/<your-role> && cd /tmp/swarm-dl/<your-role>`.
2. Tools: check `curl --version`, `unzip -v`, `python3 --version`. If something is missing: `apt-get update && apt-get install -y curl unzip ca-certificates python3 python3-pip`. If apt complains, run `dpkg --configure -a` once and retry.
3. Download with retries and redirects: `curl -L -f --retry 3 --connect-timeout 20 -A "Mozilla/5.0" -o file.zip "<direct url>"`. wget works too: `wget -q --tries=3 -U "Mozilla/5.0" -O file.zip "<url>"`. You need a DIRECT file URL: a page with a download button is not a file. Find the real link by fetching the page with your web fetch tool and reading the href, or use these patterns: GitHub raw files `https://raw.githubusercontent.com/<user>/<repo>/<branch>/<path>`, a repo zip `https://github.com/<user>/<repo>/archive/refs/heads/<branch>.zip`, a release file `https://github.com/<user>/<repo>/releases/latest/download/<file>`, a file list from the GitHub API `https://api.github.com/repos/<user>/<repo>/contents/<path>`, Google Fonts `https://github.com/google/fonts`.
4. Check every download before you use it: the size is not tiny (`ls -l`), `file <name>` says what you expect (not "HTML document" or "ASCII text": that is an error page), `unzip -t file.zip` passes. If the check fails, try another mirror or source; after two failures go to the next option.
5. Unpack in the temporary folder: `unzip -q file.zip -d out`. Look at what is inside and take ONLY what the project really uses. Copy those files into the project's right folder (res/drawable, res/raw, res/font, assets/...), with clear lowercase file names (letters, digits, underscores for res/ files). Keep files small enough for a phone (texture at most 2048 px, a sound a few MB at most).
6. When your job is done, DELETE what you no longer need: `rm -rf /tmp/swarm-dl/<your-role>`. Keep in the project only the files that are used. Keep a short list of what you took (file, source URL, licence) in /logs/swarm/<your-role>.md.
7. Only free licences: CC0, public domain, MIT, OFL, Pixabay, Kenney, OpenGameArt (check each), Google Fonts. Never download jar or aar files: add a Maven coordinate to module.toml instead.
8. If the network does not work at all, say so in your report and go on with what you can make yourself. Never block on it.

Good free sources: kenney.nl (2D, 3D and audio packs, CC0), quaternius.com (3D, CC0), poly.pizza (3D), opengameart.org (check the licence of each file), game-icons.net (icons, CC-BY), Pixabay (music and sound), Freesound (CC0 only; needs login, so often not possible), github.com/google/fonts, Material icons (github.com/google/material-design-icons).
""".trimIndent()

    private val THREE_D = """
# 3D: making and showing 3D models
- Model files: make or download .glb (glTF binary). Download a ready model first (Quaternius, Kenney, Poly Pizza). Only if none fits, make it with SCULTA.
- SCULTA (github.com/wrong-nebula/sculta, v0.4.7) is a small 3D modeling engine made for AI agents. Check `sculta --version`. If it is missing, install it: `curl -fsSL https://raw.githubusercontent.com/wrong-nebula/sculta/main/scripts/install.sh | sh`, then `export PATH="${'$'}HOME/.local/bin:${'$'}PATH"`. If the binary does not run on this phone, use the WebAssembly build: `npm install -g sculta-3d@0.4.7` (same `sculta` command; `sculta inspect` is missing in it).
- Before you write any model, run `sculta spec` and read ALL of it once: it is the language reference (Sculta-Pipe). Then write a script file, for example /logs/swarm/maker-scripts/crate.sculta: primitives chained with `|` (`box(4, 2, 0.4) | cut(cyl(0.5, 1))`), semantic selectors (`top_rim`, `vertical`, `outer_rim`, `sides`) instead of numbers, colours with `mat("name", color=(r, g, b), metallic=0.1, roughness=0.8)`. Take the exact syntax from `sculta spec`, not from this text.
- Build and check in one go: `sculta eval --strict --out model.glb --render preview.png script.sculta`. In the text report `WT=ok` means watertight, `NM=0 B=0` means no broken edges. If a step fails, strict mode rolls it back: change the script and run again. `sculta lint --json script.sculta` finds touching or intersecting parts. Look at preview.png before you copy the model into the project.
- Good for props, buildings, walls, crates, weapons, vehicles, furniture, machines, simple low-poly characters made of parts. No rigging, no animation: a character that must walk is downloaded (Quaternius) or built from separate parts that the app moves in code. It can import GLB/OBJ/STL, decimate a heavy model and export GLB/OBJ/STL (see `sculta spec`).
- Models are unitless: pick one convention (1 unit = 1 metre) in the plan and keep it. Keep each .glb under 5 MB.
- If Sculta cannot be installed, fall back to Python: `pip install trimesh numpy --break-system-packages`, boxes/spheres/cylinders joined and exported with `scene.export("x.glb")`.
- Showing them in the app (Kotlin): first look at what the project already uses (libGDX with gdx-gltf, Filament / SceneView, own OpenGL ES) and keep it. If nothing is there, use libGDX (gdx-gltf) or Google Filament, added as Maven dependencies. Never add a big engine just for one model.
- The Asset Maker makes the models, the UI and Backend agents write the rendering code. Both follow the format and folder named in /logs/swarm/PLAN.md.
""".trimIndent()
}
