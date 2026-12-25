# RaveX 1.6

## December 19, 2026

### Overview
RaveX 1.6: ClickGUI color picking reworked with an inline HSV/alpha editor and a shared color clipboard, HUD modules overhauled plus a new `PotionsHud`, `Scaffold` gained silent rotations and new modes, `NoSlow` gained `GrimSlow`, `NoPush` now cancels fishing rod pulls, the `ShieldFucker` hook and module were removed with shield breaking folded into `KillAura`, CI was split into `ci.yml` / `release.yml` with a reusable notify composite action, with all natives rebuilt.

### MainMenu & UI
- **ClickGUI** color parameters reworked: `ParameterElement` gained an inline HSV saturation/value picker with drag handles, hue and alpha sliders, a shared color clipboard (copy/paste with flash feedback carrying theme and rainbow flags) across all modules, smooth mode-switch sliding pill, per-chip scale animations (`CHIP_SCALE 0.85`), and an inline color preview height of `103`; `ColorPaletteModal` adjusted to match the new flow.
- **ClickGUI** parameter descriptions added for every `ClickGui` setting in `LanguageUtility` EN entries: accent color modes (`Static`, `Fade`, `Rainbow`, `DoubleColor`), backdrop and panel opacities, outlines, button height, panel width, corner radius, module counter, companion image and its type, GUI scale, gear spin speed, and option animation smoothness.
- **ClickGUI** category panels reworked: height clamped to 70% of the viewport with inset bottom padding, nine-slice drop shadow under the card, blurred tint alpha blending, active category outline glow driven by eased panel alpha, crisp 1:1 device-pixel header icon, and an enabled/total counter badge in the header when `ModuleCounter` is on; module buttons and the search/toolbar matched the same card hover and outline treatment.
- **HudEditor** panels reworked: `HudPanel` fixed width `128` with header height `26`, smooth scroll with scroll sound feedback, clamping to `MAX_INLINE_HEIGHT`, flash highlight when a module is toggled from outside the editor, and Acrylic Blur resolved from `ClickGui` or `Hud`; `HudModuleEntry` reworked to match with toggle flash and row animations.
- **MainMenu** build pill simplified: the client version pill next to `Build:` is now a plain frosted Acrylic Blur capsule with a dark tint fill, thin accent outline and solid white version text, replacing the neon bloom, gradient metallic text and status dot pill; the AWT texture pipeline for it was removed.
- **WatermarkHud** reworked: `ShowVersion`, `ShowUser`, `ShowFps` and `ShowTime` toggles, regional local time resolved through a new `ravex_jni` native call (`nativeGetLocalTime`) with OS region and dynamic timezone handling and a Java fallback, cached and re-polled at most every 250 ms.

### Render
- **TextureLoaderUtility** icon downscale rewritten with alpha-premultiplied area averaging so `64`px module icons and `32`px compact icons keep clean edges without fringes.
- **Render2DUtility** added pixel-perfect circle, checkmark and slider knob helpers with device scale helpers (`getGuiUnitDeviceScale`, `getEffectiveDeviceScale`) and a smooth checkmark texture for crisp 1:1 rendering; HUD icon and text helpers updated accordingly (`HudRendererUtility`).
- **MixinParticleEngine** and **MixinLivingEntityRenderer** render fixes aligned with the HUD overhaul.

### Combat, Movement & Player
- **ShieldFucker removed**: the C++ hook (`src/main/cpp/hooks/shieldfucker`), its CMake subdirectory entry, `ravex_shieldfucker.dll`, `libravex_shieldfucker.so` and the standalone `ShieldFucker` module were deleted; shield breaking now lives in `KillAura` (`ShieldFucker` toggle, axe swap with slot return, reblock grace ticks).
- **KillAura** reworked shield and sprint interplay: `Shield` modes (`Ignore`, `Pause`, `Unblock`) with unblock delays and reblock grace, sprint suppression while shield ticks are active, `Sprint` modes (`Normal`, `Legit`, `HvH`) with sprint reset packets, `Snap2` interact timing and GCD-stepped yaw/pitch stepping, wandering hitbox aim point with bounds clamping, raytrace with previous and next tick box extrapolation plus close-range angular cone fallback, and TargetESP appear/disappear easing (`RaveXV1`, `Circle`, `Square`).
- **Scaffold** rewritten rotation handling: `Mode` options (`NCP`, `NCPStrict`, `Grim`, `Vanilla`, `Strict`), silent rotations with sent yaw/pitch hold, `shouldCorrectMovement` / `shouldBlockSprint` shared with `KillAura`, best face aim point and block raycast helpers; `MixinLivingEntityTravel` applies `KillAura` or `Scaffold` silent rotations without fighting `FreeLook`.
- **NoSlow** gained `GrimSlow`: item use speed multiplier handling (`modifyItemUseSpeedMultiplier`) and `GrimSlow` vanilla tick checks in `MixinNoSlowDown`.
- **NoPush** added `FishingRod` (default on): `MixinFishingHook` cancels rod pull entity events and hook entity events for NoPush, preventing fishing rod knockback.
- **PacketMine** silent rotations applied in the client tick mixin next to `KillAura` and `Scaffold`; `MixinLocalPlayer` blocks `canStartSprinting` while `KillAura` or `Scaffold` sprint suppression is active and cancels `startUseItem` when `KillAura` shield use suppression is active; `Scaffold.onPreTick` hooked from the client tick.
- **HUD modules** overhauled visuals: `CoordsHud` icon layout with colored axis labels, `FpsHud`, `TpsHud`, `SpeedometerHud`, `ServerBrandHud` and `CurrencyHud` aligned to the new helper set; new **PotionsHud** HUD module with `ShowHeader` and `Shadow` options rendering active potion effects with icon tiles.

### Client
- Temporary broken/fixed mixin files (`MixinAbstractContainerScreen.java.broken`, `.fixed`) cleaned up.

### Native & Build
- Bumped `mod_version` to `1.6` in `gradle.properties` and fixed the `org.gradle.vfs.watching = trues` typo.
- `src/main/cpp/jni/jni_bridge.cpp` added `nativeGetLocalTime` with Windows region and timezone conversion for `WatermarkHud`.
- All bundled natives rebuilt (`ravex_*.dll`, `Release/` tool binaries) with `ravex_shieldfucker.dll` and `libravex_shieldfucker.so` removed.

### CI/CD
- Monolithic `release_and_notify.yml` deleted and replaced by `ci.yml` (light `compileJava` + `test` on pull requests and non-main pushes) and `release.yml` (native builds, launchers and release only on main/master and tags); Telegram and Discord notification logic extracted into the reusable composite action `.github/actions/notify`.

## December 25, 2026

### Maintenance
- Removed the native SHA-256 manifest helper (`scripts/sync_native_manifest.py`), its Gradle tasks (`syncNativeManifest`/`verifyNativeManifest`) and the "Verify native manifest" CI step; manifests are now maintained statically in `NativeLoader`/`NativeBridge`.
- Simplified `.githooks/pre-commit` to run `compileJava` + `test` (with a Windows-compatible `gradlew.bat` path) and added `.gitattributes` (`eol=lf`) so the hook keeps working after checkout.
- Cleaned stale documentation and references: removed Lua sections/addon links from `README.md` and `CONTRIBUTING.md` (Lua integration was already removed), removed the unused `desc_ShieldFucker` keys from `LanguageUtility`, and removed the stale `ShieldFucker` entry from the website GUI preview. `KillAura.shieldBreaker` remains the live shield-breaking option.
- Verified the update pipeline end-to-end (download, SHA-256 verification, install with backup, relaunch); no further code changes were required.
