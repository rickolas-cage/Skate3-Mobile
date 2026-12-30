# Skate3Recomp v2.1.1 selective integration

These notes record the selective integration of non-breaking changes from
`mchughalex/Skate3Recomp` `v2.0.2` through `v2.1.1` and
`mchughalex/rexglue-skate3` (`skate3-sdk-clean`) into **Skate3-Mobile** and the
companion runtime fork `rickolas-cage/rexglue-skate3-android`. Existing Android
and Retroid Pocket 6 fixes documented in [RP6_INTEGRATION.md](RP6_INTEGRATION.md)
and [V2_1_RELEASE_CHECKS.md](V2_1_RELEASE_CHECKS.md) are preserved.

## Source provenance and scope

- Upstream app range: `mchughalex/Skate3Recomp` tag `recomp-v2.0.2`
  (`f6e0ae87fdfecbadb5c1e36c55d66a744187a3cd`) -> tag `recomp-v2.1.1`
  (`9d555f800e7de0ae807919cea44329e496c8384b`), 45 commits total (34 app/docs/build
  commits + 11 pure SDK submodule bumps).
- Upstream runtime range: `mchughalex/rexglue-skate3` (`skate3-sdk-clean`)
  `7eb0faf7787f5e01333c228b8e3f03c32f7295ea` ->
  `8cc12cdc3615e3945d2435e6fabcd47e97102b93` (33 commits).
- Android runtime base: `Buku313/rexglue-skate3-android` branch `android-arm64`
  at `edd4344723ecac3ffa18c5dcd2fcc268f468ff9e` (common ancestor with upstream
  SDK: `7eb0faf`).
- App base: `Skate3-Mobile` `df86471` (`main`).

## Already present in Skate3-Mobile

The following upstream changes were already present or superseded in `HEAD` /
`edd4344` and were not duplicated:

- **`415c7ee` (`src/skate3_instance_free_defer.cpp`)**: Already implemented in
  `src/skate3_heap_check.cpp` (`skate3_instance_free_defer_ms`, `sub_82990A58`,
  `sub_82792040`, defaulted to `250` ms in `src/skate3_android_defaults.cpp`).
  Adding `skate3_instance_free_defer.cpp` would cause duplicate symbols.
- **`c47b536` (custom map VB trailing bytes + `k_32_32_32_FLOAT` UVs)**: Already
  handled in `src/skate3_native_scene.cpp` and
  `src/skate3_native_scene_gpu.cpp` (`case 57:`).
- **SDK pins and runtime behaviors in `edd4344`**:
  - `bdb4bc6` / `fe7ccb0` (stock `imgui` v1.92.5): Already pinned (`6d910d54`).
  - `f4a7b18` / `f5f2e00` (POSIX `suspend_count_` published with `state_`):
    Already present via Buku `53e4dda`.
  - `5b492e5` / `015de2d` (initial `SDL_GetGamepads` sweep): Already adopted at
    startup in `sdl_input_driver.cpp`.
  - `5b492e5` / `7e3daa7` (POSIX `WaitMultiple` busy-spin): Already handled by
    RP6's `NotifyWaitAny()` condvar wakeup.
  - `5b492e5` / `1b587a7` (steady SDL audio pacing): Already handled by RP6's
    `ReleasePacedCredits` / `audio_even_dispatch` pacer.
  - `4b1c2fc` / `84ac7a5` (O(destroyed) RHI view binding retirement): Already
    handled by RP6's reverse index in `FlushDissolvedViews()`.
  - `4b1c2fc` / `d0e685c` + `02fb4ce` (`ignore_thread_priorities` default and
    `>= +15` band): Already `true` with `>= 15` / `<= -15` thresholds.
  - `ClearSyntheticInput()` and `native_render_targeted_readback_min_interval_ms`
    already exist in `edd4344`.
  - `rex::path_to_utf8`, `rex::to_path`, `rex::memory::Protect`, and
    `Window::QueryDisplayRefreshHzImpl()` already exist in `edd4344`.

## Ported in this integration

### App-side (`Skate3-Mobile`)

- **`86a6438`**: Added BSD 3-Clause `LICENSE` matching Skate3Recomp / ReXGlue /
  Xenia.
- **`5d557f4` (`src/skate3_demo_path.cpp`)**: Added
  `skate3_frontend_movie_min_play_ms` (default `1500` ms, hot-reload) and
  `s_skip_pending` so early A/Start presses on frontend movies (presence context
  `0`, e.g. the new-career clip, #184) wait instead of skipping on frame 0.
  Merged cleanly with Android's existing RP5/AYN Thor
  `skate3_boot_movie_watchdog_ms` boot-only watchdog and its 1-second
  natural-end disarm logic.
- **`dbbf17a` (subset, `CMakeLists.txt`)**: Added `-ffile-prefix-map` local
  source/build path stripping for Clang/GCC non-MSVC release builds
  (`Release`, `RelWithDebInfo`, `MinSizeRel`; supported by NDK `27.2.12479018`).
  Mobile's `project(skate3 VERSION 2.0.0 ...)` and all Android flags/targets
  (`-Wl,-z,max-page-size=16384`, `SNAPPY_HAVE_NEON_CRC32`, `libadrenotools`,
  `-flto=thin`) are unchanged.
- **`20119af` (`CMakeLists.txt`)**: When `SKATE3_TITLE_UPDATE_PACKAGE` is unset,
  accept pre-installed TU3 `default.xexp` and `data/webkit/EAWebkit.xexp` in
  `SKATE3_GAME_DATA_ROOT` if their SHA-256 hashes match `kPayloads` in
  `src/skate3_title_update_installer.cpp`, staging them directly for codegen.
- **Scene/GPU pure C++ ports** (no SPIR-V or descriptor-layout changes):
  - `7978ad2`: `src/skate3_texture_565.h` and Xenos `k_5_6_5` cubemap R/B swap
    fix in `src/skate3_native_scene_gpu.cpp`.
  - `3a2db72`: `src/native/skate3_native_sheet_twins.h`,
    `src/native/skate3_native_sun_guard.h`, BVH sheet-twin detection,
    `SunAxisCandidate`, and `FrameScene` `shadow_capture_frame`/`shadow_age`
    tracking.
  - `2dfd2c3`: `LookupLwBone0`, ortho shadow-pass lighting capture guard,
    12-float `g_frame_char_refresh` match, `CharRowsMesh` fallback, and
    skinned-clone identity pairing (excluding the `ActiveHallOfMeatShader`
    branch because HoM shaders are deferred).
  - `bcf4f22`: Exact `std::fabs(flag_x - 1.0f) <= 1e-6f` check in
    `src/skate3_native_scene.cpp`.
  - `ed5b6da`: Serve shadow color floor (`cb[20..23]`) whenever
    `scene.shadow_valid` in `src/skate3_native_scene_gpu.cpp`.
  - `17ec984`: Unthrottled skater portrait readbacks in skater menus
    (`PortraitMenuActive` / `UpdatePortraitReadback`).
  - `a8e7a59` + `d824089` safe subset: 2-poll `pending_payload_fp` streaming
    revalidation while preserving HEAD's `tex_pending_first` guard and flush
    clear, and adding the `tex_pending_first.size() > 2048` `std::erase_if`
    prune.

### Runtime fork (`rickolas-cage/rexglue-skate3-android`, `android-arm64`)

Scoped runtime commits adapted onto `edd4344` while preserving all existing
Android/RP6 changes (see the runtime fork diff for final reviewed commit SHAs):

- **`6dc1de1`**: Initialize `guest_presence` context to unset (`0xFFFFFFFFu`)
  instead of `0`.
- **`ce356a3`**: Honor `ignore_thread_priorities` in `XThread::Create`, clamp
  `SCHED_FIFO` to `[min, max]`, remove `EINVAL` `assert_always`, and log `EPERM`
  once (`threading_posix.cpp`, `xthread.cpp`).
- **`597e0fb`**: Pace `SilentAudioDriver` at 5.33 ms cadence and destroy fallback
  drivers safely (`audio_system.cpp`, `sdl_audio_system.cpp`).
- **`73e70a0`**: Allow targeted skater preview readback at 1x resolution
  (`vulkan/command_processor.cpp`).
- **`8cc12cd`**: POSIX auto-reset event FIFO direct handoff
  (`threading_posix.cpp`), guarding `LockRobust()` on
  `REX_HAS_ROBUST_MUTEX` (`REX_PLATFORM_LINUX && !REX_PLATFORM_ANDROID`, since
  Bionic lacks `PTHREAD_MUTEX_ROBUST`) and preserving RP6's `NotifyWaitAny()`.
- **`203fdea`**: VFS most-specific full-component symbolic link match
  (`virtual_file_system.cpp`).
- **`da606f9`**: Shortest round-tripping TOML float serialization (`cvar.cpp`).
- **`3c4b1dc`**: Log SDL audio driver, device, format, and buffer size on init
  (`sdl_audio_driver.cpp`).
- **`7dd7f58`**: Fault-safe `rex::debug::ReadMemory` and guest state dump in
  `InvalidFunctionTrap` (`dbg_posix.cpp`, `function_dispatcher.cpp`), keeping
  Buku's `RecoverKnownSkate3InvalidCallback` and null-callback skip (on Android
  `ReadMemory` currently returns `false`, so `InvalidFunctionTrap` logs
  registers only and marks guest memory/stack words unreadable).

## Intentionally deferred

- **Reversed-Z depth (`4d7cad2`) and character body fade (`f4d7929`)**: Both
  require SDK depth-compare enums absent from `edd4344`
  (`nrhi::CompareFunc::kGreaterEqual` / `kEqual` in `native_rhi.h`, commits
  `a89310c` / `ba1bc0b`) plus updated SPIR-V blobs (8 depth-pass blobs for
  reversed-Z including `photo_fx.hlsl:ps_depthpack` `1.0 - d`, which breaks
  forward-Z if ported alone).
- **Remaining `recomp-v2.1.1` shader packs (`b233957`, `d2a1104`, `d824089`,
  `4ed65a7`, `38c1d37`, `5dee6cf`, `fde545c`, `30460d3`, `b4bb3b6`, `26a8c11`)**:
  Hall of Meat, ScreenFx (requires adding a `screen_fx` layout/family entry to
  `tests/rp6/check-shaders.py`), hair, vehicle, LivingWorld ped, spline,
  traffic light (`fam 20`), and `photo_fx` changes are deferred until they can
  be verified on Adreno hardware with Android's runtime 2-set descriptor
  remapping (`RemapTableDescriptorSets`, stride 8).
  - **ABI note (`ch_body_fade`)**: Upstream `k_scene_ps_main*` reads
    `ch_body_fade` from `b2` row 18 (bytes `288..303`). `HEAD` reserves 512 B
    slots in `src/skate3_native_scene_gpu.cpp` but only copies
    `sizeof(item.char_rows)` (288 B). Any future port of `recomp-v2.1.1`'s
    `k_scene_ps_main*` blobs without `f4d7929` must zero bytes `288..303` (or
    the full slot/default row 18) to prevent reading uninitialized ring data.
- **SDK items deferred**: `PlayerOneMap` (`352dccb`), `QueryProtect` in-memory
  shadow (`f35157c`, needs Android `mprotect`/alignment device testing),
  `00754f7` / `4e44833` (Windows CP1252/Unicode paths), and D3D12/GTK/macOS-only
  commits (`3bdf42a`, `25cd28a`, `ca9e041`, `38061f9`, `81d3d22`, `d3833af`,
  `69e2924`, `b869b24`).
- **Desktop-only app commits**: `fc50ac0` / `3389133` (Steam Deck launcher and
  present preset), `f2bfb13` (desktop KB/RMB freecam input), `6a07365` (Windows
  icon helper cleanup), `95c96d7` (headless `--skate3_prepare_iso`), `12cf39c`
  (Windows Unicode APPDATA paths), `019787b` (F12 visual benchmark / camera
  recorder), and `CMakeLists.txt` desktop version bumps (`dbbf17a` floor,
  `9d555f8`).
