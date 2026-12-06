# RaveX 1.5.1

## December 6, 2026

### Overview

**RaveX 1.5.1** brings a winter visual refresh, real-time **Acrylic Blur** across the entire interface (MainMenu, ClickGUI, Color Palette, HUD, Notifications, and native Win32 tools), crisp upgraded font rendering, smooth **inventory & container opening animations**, frosted **Glass** hand shaders, a reworked **ArmorHud**, and major combat & movement improvements (**AutoCart** Insta-Cart rewrite, **KillAura** rotation & hit-registration fixes, **BasePlace** rewrite, **AutoCrystal** inventory crystal swap, **MultiTask** attacking while eating, and **NoPush** full liquid support).

#### New main menu
![New main menu](https://raw.githubusercontent.com/StormDevzz/RaveX/main/.github/media/1.5.1/new-main-menu.png)

#### New Acrylic Blur effect for ClickGUI
![New Acrylic Blur effect for ClickGUI](https://raw.githubusercontent.com/StormDevzz/RaveX/main/.github/media/1.5.1/clickgui-acrylic-blur.png)

#### Inventory opening animation
![Inventory opening animation](https://raw.githubusercontent.com/StormDevzz/RaveX/main/.github/media/1.5.1/inventory-open-animation.gif)

#### Container opening animation
![Container opening animation](https://raw.githubusercontent.com/StormDevzz/RaveX/main/.github/media/1.5.1/container-open-animation.gif)

---

### MainMenu & UI
- **MainMenu** winter atmosphere added: high-resolution animated `ravexv2` logo with alpha-bleed edge cleanup and soft glow, rotating crystalline 128x128 snowflakes, frosted Acrylic Blur `1.5.1` build pill, custom Acrylic Blur buttons (with `CustomButtons` toggle to restore vanilla buttons and optional IAS account-button support), and a `Website` button opening `https://ravex-community.vercel.app/`.
- **Fonts** rendering pipeline upgraded for crisp 1080p and 2K clarity: 1024x1024 4-mip-level font atlases, trilinear + 4x anisotropic sampling with tuned LOD bias, fixed Mojang intensity shader edge halo/alpha cutoff (via `MixinVanillaPackResources`), and `oversample: 8.0`.
- **ClickGUI** Acrylic Blur fixed and re-enabled across category panels, toolbar, search bar, module descriptions, and **ColorPaletteModal** (with circular alpha checkerboard preview and soft shadow): mid-frame backdrop capture now includes `ClickGui.Background` (gradient + animated bottom accent glow with its own open/close animation), `GuiParticles`, and HUD seamlessly without cutout mismatches. Added an independent `AcrylicBlur` toggle in `ClickGui` (enabled by default), and unified default accent/outline/menu/notification colors to `#40A9F8` (`0xFF40A9F8`).
- **ClickGUI** category drag highlight reworked into a smooth vector rounded outline with frame-rate-independent fade animation and uniform corners; toolbar buttons (`Macros`, `Profiles`, `Configs`, `Reset`, `HUD`) received a new hover animation with scale lift, outer accent aura, glass sheen, and expanding center-out indicator bar.
- **ClickGUI** search redesigned with an expanding search bar, accent focus halo, bottom underline, pulsing caret, sliding result-count chip, smooth row/panel collapse & reveal transitions (without the black button flash), and rounded accent match highlights.
- **Text Inputs** unified across the entire UI (`ClickGUI` search, numeric & string module settings like `Range`/`H-Speed` in `ClickGUI` & `HudEditor`, `ColorPaletteModal` hex field, `Configs`, `Profiles`, `Macros`, `AutoReGear`, `InvClean`, and block/entity browsers) with full text selection (mouse drag, double-click select-all, `Shift` + arrows, `Home`/`End`, `Ctrl+A`), clipboard (`Ctrl+C/X/V`), word navigation (`Ctrl+Left/Right/Backspace/Delete`), horizontal auto-scroll, pulsing caret, and automatic I-beam text cursor switching across all editable text & numeric fields.
- **GuiParticles** added the `Snow` mode using `snowflake.png` with gentle downward drift, horizontal sway, and rotation, plus smooth open/close fade-and-scale transitions synchronized with ClickGUI.

### Render
- **Shaders** added the `Glass` mode for first-person hands and held items: live optical Acrylic Blur refraction with frosted bokeh, subtle prismatic edge dispersion, and beveled Fresnel rim highlights. Both `Color` and `Players` settings are automatically hidden/disabled in `Glass` mode (so `Glass` applies exclusively to first-person hands & held items), and the module description (EN/RU) was updated to reflect its shader and frosted Glass effects.
- **NameTags** now displays target absorption/extra health (from Golden Apples / Enchanted Golden Apples) in gold (`+N`) alongside regular health.
- **ESP** `Box2D` mode fixed to always render reliably via the world projection matrix, compute horizontal box width perpendicular to the camera-to-entity vector so the box never shrinks or expands while circling an entity, and upgraded visuals with crisp outer/inner contrast shadows, subtle glass tint fill, and corner highlights.
- **NoRender** added `HitParticles` in the `Particles` group to hide combat hit/crit particles (`CRIT`, `ENCHANTED_HIT`, `DAMAGE_INDICATOR`, `SWEEP_ATTACK`).
- **Shaders** color & translucency pipeline reworked across main hand, offhand, held items, and shields (`FlatHandType`, `ItemTranslucentType`, `HandRenderState`, `ShieldRenderState`, and updated render mixins): all shader effects honor the picked color and alpha on both hands (FireAura breathes evenly, EnergyGlow pulses in moving bands, Chroma drifts around the chosen hue, and offhand/shield items fade identically to the main hand).
- **TunnelESP** fixed corridor side-wall axis checks (which previously prevented any tunnel from matching), added ceiling validation for 1x2 through 3x3 tunnels, and added heightmap culling so nearby and newly dug tunnels appear immediately.
- **Hat** (formerly `ChinaHat`) modes reworked and expanded: added the `Christmas` mode rendering a depth-tested 3D Santa hat with a fluffy snow-white fur cuff, drooping crimson velvet cap behind the head (properly occluded from front view), and a 3D white pom-pom; `HatV1` is a smoother tapered cone with a soft brim and rim; `HatV2` has a slimmer drooping brim with a colored hat band instead of a white ring; `ChinaHat` stays intact. Fixed helmets (Netherite, Diamond, etc.) clipping through all hat modes by adjusting vertical clearance and hat scale when head armor is equipped, and fixed the hat spinning wildly when circling targets with `KillAura` by wrapping head yaw with `Mth.rotLerp` and shortest-arc exponential smoothing.
- **Animations** added `SmoothInv` for smooth scale/slide open and close animations of inventory/container screens — including synchronized scaling of the 3D player preview inside Survival and Creative inventories, staggered diagonal pop-in/out animations for every slot item (including the 2×2 crafting grid), animated "Crafting"/"Создание" label, spring pop-in/out for the green Recipe Book button, smooth open/close slide & scale for the Recipe Book panel, and smooth slide/scale transitions for active status effects in the inventory; added `ChatOpen`, `ChatOpenMode` (`Slide`, `Pop`, `Fade`), and `ChatOpenSpeed` inside the `Chat` group, added a customizable `Sneak` camera group (`SneakMode`: `Smooth`/`Spring`/`Linear`/`Instant`, `SneakSpeed`, `SneakDepth`), and fixed `SmoothCamera` rotation jitter in third-person view and crouch/shift vertical jump jitter by smoothing the player position separately from the smoothed eye height and camera orbit arm.
- **KillEffects** added the `Sound` section (`SoundMode` and `SoundVolume`) with classic killstreak announcer sounds (`FirstBlood`, `DoubleKill`, `TripleKill`, `UltraKill`, `MonsterKill`, `Rampage`, `Godlike`, `Headshot`, `Killstreak`, and `Random`).
- **Skeleton** removed the `Glow` setting; skeletons are now rendered as clean lines with the configured width.
- **Tracers** fixed rendering for targets behind the player using camera-space direction so lines always point to the correct screen edge.
- **BlockOutline** now uses the block `VoxelShape` and renders every shape box, properly outlining slabs, flower pots, heads, and other non-full blocks while keeping `Thin` and `Thick` styles for full blocks; added a clean optional `Shader` toggle for a subtle breathing glow gradient and dual-pass bloom outline.
- **FreeCam** keeps the vanilla block outline stable by recalculating `hitResult` every frame from the interpolated camera position and rotation.
- **Borders** current chunk outline is always enabled and glides with sub-block, frame-rate-independent nanosecond exponential smoothing horizontally across chunk borders and vertically with interpolated player Y (eliminating integer rounding and 20 Hz vertical stutter).
- **SourceFiller** added `Render` and `Color` settings and smoothly animates water source highlights (fade, scale, and slide).
- **SwingAnimation** added the `Vanilla` mode where `Speed` also applies (`Speed = 1.0` preserves the exact vanilla swing duration).
- **CityESP** module and its localization entries were removed.

### Combat
- **AutoCart** rewritten for fast Cart PvP ("Insta-Cart"): strictly checks all requirements (Rails, TNT Minecarts, a `Flame`-enchanted Bow, and Arrows), picks an adjacent block around the target with unobstructed arrow line of sight (never placing inside the target or self), stacks 1–4 TNT minecarts, and reliably syncs carried slot, aim rotation, minimum 4-tick Flame bow charge, and clean release packets so placed or existing TNT minecarts detonate immediately.
- **AutoCrystal** now pulls end crystals from the inventory by default (`SwapInventory`), so CA can place crystals without holding one; `SwapMode` still offers `Silent`, `Strict`, and `None` (based on RSSLord's suggestion from Discord).
- **KillAura** and **AutoCrystal** TargetESP (`Circle`, `Square`, `RaveXV1`) now animate in and out smoothly when acquiring, switching, or losing targets, using exact frame partial-tick interpolation; **KillAura** hit reliability fixed across `Tracker` and other rotation modes (initialized yaw/pitch on enable, computed fresh per-tick rotations in `onPreTick` before `sendPosition` with no 1-tick lag or duplicate steps, normalized yaw wrap, centered X/Z hitbox aiming for reliable server-side hit registration, fixed `Alternative`/close-range raytrace checks, and prevented `SmartCrits` soft-locks in water/ladders/low ceilings).
- **BasePlace** rewritten as a full Java module following `AutoCrystal.currentTarget`: reuses AutoCrystal damage, range, and wall-range settings, predicts target movement, includes armor/toughness/line-of-sight calculations, searches hotbar obsidian by default (`SwapInv` optional, no crystals required in inventory), clears stale base positions, and disables itself with a notification (Toast or chat per Notifications `Mode`) when AutoCrystal is off or has no target.
- **Surround**, **Trap**, **SelfTrap**, **BasePlace**, and **AnchorAura** block highlights now smoothly animate in and out (fade + scale) when toggled on or off; **Surround** also hides `Animate` when `Render` is disabled.

### HUD
- **Hud** added the `AcrylicBlur` toggle (enabled by default), independently controlling Acrylic Blur for HUD modules, `KeystrokesHud`, `TargetHud`, notifications, and `HudEditor` without affecting `ClickGUI` or `MainMenu`. Removed the legacy `Drag` toggle so HUD layout editing happens cleanly in `HudEditor` (or chat dragging).
- **HudEditor** added smooth spring pop-in/out animations when toggling HUD modules, prevented duplicate in-game HUD rendering while the editor is open, and returns to `ClickGUI` when opened from it (including via `Hud.HudEditor`).
- **KeystrokesHud**, **TargetHud**, and **HudEditor** (panel, descriptions, and bottom scale hint) now use Acrylic Blur with smooth vector rounded outlines; **TargetHud** clearly displays Golden Apple / Enchanted Golden Apple absorption health (both golden bar segment at full HP and auto-fitting gold `+N` text that never overlaps gear icons) across all styles (`Classic`, `Sexy`, `New`); fixed vertical Acrylic Blur stretching on tall expanded `HudEditor` lists (e.g. `CurrencyHud`) by removing vertex UV clamping and clamping `HudPanel` height to the viewport, and fixed tilted `HudPanel` list clipping/disappearing while dragging by avoiding rotated `enableScissor` boxes during tilt transforms.
- **ArmorHud** rewritten with a modern Acrylic Blur card, recessed glass armor tiles, smooth pop-in/out and container-width animations when equipping or removing armor, per-slot equip/unequip transitions, animated durability bars with low-durability pulse, optional percentage labels (`ShowPercent`), and clean `H/C/L/B` empty slot placeholders.
- **Radar** entity blips now use full `partialTicks` interpolation, exponential world-position smoothing, and sub-pixel circle rendering so dots glide smoothly without 20 Hz jitter.
- **ChatHud** background and Acrylic Blur removed so it acts purely as a clean chat position anchor.
- **MediaHud** timeline fixed (corrects stale browser SMTC positions with `LastUpdatedTime` and smoothly extrapolates every frame), metadata refreshes faster without PowerShell fallback blocking native queries, and the active media player's real Windows application icon and process name are displayed via `ravex_mediaquery.dll` and `SystemUtility`.
- **WatermarkHud** version text now uses a smooth travelling highlight with a soft gradient and sub-pixel vertical drift instead of per-character blinking.
- **InvPreviewHud** animates the hotbar selection highlight with a spring animation and skips redundant item decorations for single undamaged items.
- **SpeedometerHud** smooths speed changes and unit switches with a spring animation.
- **ArrayListHud** added the `Animation` setting (`Default`, `Slide`, `Fade`, `Bounce`, `Wave`) with blue-white highlight animations and immediate preview when switching modes.
- **FpsHud** added the `Instant` option calculating FPS from the last 12 frame times every frame.
- **IndicatorsHud** description corrected to health, armor, TPS, speed, and knockback indicators.
- HUD rendering is skipped entirely when hidden with `F1`, and entity scanning is skipped when `ESP`, `Tracers`, `NameTags`, and `MobOwner` are all disabled.

### Movement, Player & World
- **MultiTask** improved to reliably allow attacking entities (single-click, held LMB, and `KillAura`) while eating/using items simultaneously, in addition to mining blocks while eating.
- **NoPush** `Liquid` fixed to block pushing from **all** fluids (water, Overworld/Nether lava, and any modded fluid) via `isPushedByFluid()` and zeroing fluid push velocity in `updateFluidHeightAndDoFluidPushing` without breaking fluid state detection.
- **Speed** added `InWater` and `WaterSpeed` options enabling smooth speed acceleration even while swimming or walking in water across all modes.
- **LiquidControl** collision can now be configured per liquid (`Water`, `Lava`, `Others`) with `None`, `Solid`, and `Surface` modes and a custom `SurfaceHeight`; the `Collision`, `Physics`, and `Overlay` groups start collapsed.
- **FastClimb** (formerly `FastStairs`) now supports ladders, water, and stairs with `Vanilla`, `NCP`, and `Grim` modes plus `Speed`, `WaterSpeed`, `StairBoost`, and `OnlyMoving` options.
- **Scaffold**, **AirPlace**, and **SourceFiller** block renders now smoothly animate in and out (fade + scale) when toggled on or off; **AirPlace**, **Scaffold**, and **ChestAura** also hide their render-dependent animation/fill options (`Animate`, `FadeDuration`, `Filled`) when `Render` is disabled.
- **AutoFish** removed `AntiBreak` and durability checks, simplified settings to `AutoCast`, `Swap` (`Silent`, `Normal`, `None`), `CastDelay`, `ReelDelay`, and `Timeout`.

### Chat
- Unified the `[RaveX]` chat prefix color to `#40A9F8` (`0xFF40A9F8`) across all client commands (`^bind`, `^config`, `^help`, `^ping`, etc.), chat alerts, and chat notifications.
- Custom `^` command suggestions animate their height, width, and alpha smoothly and are positioned above the input like vanilla command suggestions.
- Tab completion keeps showing hints until `Space` is pressed; `Space` inserts the space, collapses top-level hints, and shows subcommand hints when available.
- `Enter` and `Space` during Tab cycling no longer cancel the key press.

### Commands
- Added `ping` (alias `latency`) showing your current server latency in ms (tab-list with `FastLatency` fallback), or pinging any external server with `ping <address>` via `ServerStatusPingTask` and `ServerPingUtility` fallback (displaying host/port, version, player count, latency, and MOTD).
- Added `drop` (alias `dropall`) dropping all items from your main inventory and hotbar while leaving equipped armor and offhand intact.
- Added `uptime` (alias `up`) showing how long the game has been running in days, hours, minutes, and seconds.
- Added `xray` (alias `xr`) to manage the Xray module from chat (`toggle`, `add <block>`, `remove <block>`, `list`, `reset`), resolving block IDs through `Identifier` and refreshing the level renderer automatically.
- Added `connect` (alias `conn`) to join a server by address (`connect <address>`), reusing the vanilla `ConnectScreen` flow on the main thread.
- Added `website` (aliases `site`, `web`) opening `https://ravex-community.vercel.app/` in the default browser.

### Client
- Client notifications (center notifications and toasts) use rounded Acrylic Blur backgrounds (`NotificationManager`), and self-pickups display item icons and stack counts while the tracker follows the crosshair target or nearest player within 20 blocks.
- Fixed **Baritone** initializing before Minecraft created the client instance (which caused a `NullPointerException`; reported by RSSLord): default config application is deferred to the first client tick, Baritone refuses early initialization, and configs are no longer overwritten on shutdown if never applied.
- **ConfigManager** added automatic legacy config migration for renamed modules (`ChinaHat` -> `Hat`, `FastStairs` -> `FastClimb`, `AutoReplant` -> `AutoFarm`) and skips serializing `GroupParameter` headers.
- **RichPresence** switched to the bundled `DiscordIPC` Java library, connecting immediately, updating every 5 seconds, and disabling itself with a toast when Discord is unavailable.
- **Weather** detects when `NoRender` weather suppression is active, disables itself, and shows a warning in Russian or English.
- **DesktopGui** rewritten in a cleaner dark style with the `ravexv2` icon, removing the white Windows 11 DWM frame and adding native Windows Acrylic Blur Behind (`win_acrylic.hpp`).
- **Calculator** rewritten in the classic Windows 7 style with native Windows Acrylic Blur Behind (`win_acrylic.hpp`).

### Native & Build
- Bumped `mod_version` to `1.5.1` in `gradle.properties`.
- Added shared Windows 10/11 Acrylic Blur helper (`src/main/cpp/common/include/win_acrylic.hpp`) for native Win32 windows.
- Rebuilt `ravex_desktopgui.dll`, `ravex_calculator.dll`, `ravex_mediaquery.dll`, `ravex_shaderfx.dll`, and `ravex_native_manager.exe`, updating SHA-256 hashes in `NativeLoader`.
- Reworked **LoaderWindow** animations and `1.5.1` title with hover reveal and staggered intro animation.
- Added JUnit 5 unit test suite (`SearchUtilityTest`, `ColorUtilityTest`) in `build.gradle` / `src/test/`, added `.githooks/pre-commit`, and updated `AGENTS.md` and `CONTRIBUTING.md`.
