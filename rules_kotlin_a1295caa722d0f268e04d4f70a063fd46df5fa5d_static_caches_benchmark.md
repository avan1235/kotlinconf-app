# `rules_kotlin` `a1295caa` static-cache and compilation-speed benchmark

Wall-clock build times, executed action counts, and output sizes of `kotlinconf-app` before and after
moving `rules_kotlin` from `c19dc221` (`ca4b397d`) to `a1295caa` (`06b6d6f4`) and enabling
`--@rules_kotlin//kotlin/settings:experimental_native_static_caches=true`.

## Configurations

- **A — `c19dc221` (before)**: `ca4b397d`, `rules_kotlin` `c19dc221e5ecfe67dc46b24743fd09ad2ca0ee09`.
  Kotlin Build Tools API is on for JVM/Android (`.bazelrc`) and Kotlin/Native klibs (default), ABI
  jars (`experimental_use_abi_jars = True`) and header klibs
  (`experimental_native_header_klibs=true`) are on, and every Kotlin/Native link compiles all
  reachable klibs from IR to native code.
- **B — `a1295caa` (after, static caches on)**: `06b6d6f4`, `rules_kotlin`
  `a1295caa722d0f268e04d4f70a063fd46df5fa5d`, `.bazelrc` as committed
  (`experimental_native_static_caches=true` alongside `experimental_native_header_klibs=true`), and
  `-dead_strip` in `linkopts` of `//app/iosApp:KotlinConf` (matching `-Wl,-dead_strip` added by
  `kt_native_xctest_library` in `a3065249`).
- **C — `a1295caa` (static caches off)**: `06b6d6f4` with
  `--@rules_kotlin//kotlin/settings:experimental_native_static_caches=false`. Keeps the new pin and
  `-dead_strip` on `//app/iosApp:KotlinConf` while disabling `KotlinNativeStaticCache` actions,
  isolating the effect of static caching.

## Scope of the `c19dc221..a1295caa` changes

Reviewing the six commits in `c19dc221..a1295caa` and comparing action graphs with
`bazel aquery --include_aspects` defines where compilation and link times change and where they do
not:

- **In scope — debug Kotlin/Native links on macOS arm64 (`73246a89`, `a3065249`)**:
  `kt_native_cache_aspect` registers one `KotlinNativeStaticCache` action (`<name>.kncache` and
  `<name>.kncache_abi`) per `kt_native_library` and `kt_klib_import` below a debug Kotlin/Native
  link, and `KotlinNativeLink` reads those caches plus the Kotlin/Native distribution's
  `klib/cache/<target>-gSTATIC-system` cache (shipped on macOS arm64 for `ios_simulator_arm64`,
  `ios_arm64` and `macos_arm64`) instead of recompiling every klib on each link:
  - `//app/iosApp:KotlinConf` adds **109 `KotlinNativeStaticCache` actions**: 3 workspace libraries
    (`//core:core_native`, `//app/ui-components:ui_components_native`, `//app/shared:shared_native`)
    and 106 `@kmp_maven` klib / cinterop imports (`846` → `955` total actions).
  - `//app/shared:tests_ios` adds **111 `KotlinNativeStaticCache` actions**: the exact same 109
    caches (both targets transition to the identical `ios_sim_arm64` `minimum_os_version = "16.0"`
    configuration) plus 2 test-only `@kmp_maven` imports (`multiplatform-settings-test` and
    `kotlinx-coroutines-test`).
  - Across `deps(//app/iosApp:KotlinConf + //app/shared:tests_ios)`, the union contains **111
    `KotlinNativeStaticCache` actions** (`109` shared, not `220`).
- **Out of scope — JVM and Android targets (`//core`, `//app/ui-components:ui_components`,
  `//app/shared`, `//app/desktopApp`, `//backend`, `//app/androidApp`)**:
  `0` actions added, removed, or modified. `4a3a89e6` (`opts` and `resources` per group, platform,
  and alias on `kt_multiplatform_library` and `kt_multiplatform_test`) is an analysis-time macro
  feature; JVM and Android compilation already ran through the Build Tools API with ABI jars.
- **Out of scope — `-c opt` Kotlin/Native links, targets without system caches, and linking-rule
  sources**:
  - Passing `-c opt` adds `-opt` to `link_opts` of `//app/iosApp:shared`; because static caches are
    `-g` debug caches built over `<target>-gSTATIC-system`, `KotlinNativeLink` passes no
    `-Xcache-directory` flags under `-c opt` and compiles every klib with optimizations as before.
  - On hosts or konan targets without a distribution system cache or staged link dependencies, or at
    and above a target tagged `kt_native_static_cache_incompatible`, `rules_kotlin` registers the
    unchanged pre-`73246a89` link actions.
  - Sources owned directly by a linking rule (`//app/shared:tests_ios_lib`'s 6 test files) have no
    `.kncache` of their own and still compile in `KotlinNativeLink` while reading the 111 caches
    below them.

## Method

Apple M2 Max (12 cores, 64 GB RAM), macOS 27.2.1 (`26B131`), Xcode 27.0 (`27A266a`), Bazel 9.3.1,
one invocation per cell in an isolated `git worktree` with its own `--output_base` and shared local
repository cache (`0` `Fetching` / `Downloading` lines in every timed log). Each configuration ran
an untimed `bazel fetch` and `bazel build --nobuild` warm-up followed by `bazel clean` before clean
timings. Every incremental cell starts from the unmodified baseline state and injects a fresh unique
literal so Bazel's action cache never matches an earlier incremental run unless an intermediate ABI
artifact (`.abi.jar`, `.header.klib`, or `.kncache_abi`) is genuinely byte-identical to baseline.

Times are Bazel's `Elapsed time` in seconds (`Critical Path` where noted), with executed action
counts (`Build completed successfully, N total actions`) in parentheses.

## Clean builds and cross-target cache sharing

| Scenario | A: `c19dc221` | B: `a1295caa` (static caches on) | C: `a1295caa` (static caches off) | Speedup (A → B) |
|---|---:|---:|---:|---:|
| Clean `//app/desktopApp` (JVM control) | 49.2 s (342) | 48.8 s (342) | 40.4 s (342) | ~1.0× |
| Clean `//app/iosApp:KotlinConf` | 308.3 s, crit 300.6 s (846) | **255.1 s**, crit **216.5 s** (955) | 265.7 s, crit 260.4 s (846) | **1.21×** (−53.2 s; crit −84.1 s) |
| Follow-up `//app/shared:tests_ios` right after clean `KotlinConf` | 105.9 s, crit 105.4 s (32) | **11.0 s**, crit **10.2 s** (34) | 102.0 s, crit 101.3 s (32) | **9.6×** (−95.0 s) |
| Combined clean `KotlinConf` + follow-up `tests_ios` | 414.3 s | **266.1 s** | 367.7 s | **1.56×** (−148.2 s) |

Even on a cold single-target build of `//app/iosApp:KotlinConf`, splitting native code generation
out of the monolithic `KotlinNativeLink` into 109 `KotlinNativeStaticCache` actions shortens the
critical path by 43.9–84.1 s because the cache compilations overlap across all 12 cores with
Firebase's C++/Objective-C/Swift compilation, leaving an ~11 s framework link at the end. Building
`//app/shared:tests_ios` next (as `bazel build //... && bazel test //...` does) reuses all 109
shared `.kncache` trees (`315` action cache hits) and compiles only the 2 test-only `@kmp_maven`
caches plus `tests_ios_lib`, dropping from 102–106 s to **11.0 s**.

## Cached (no-op) builds

All cached rows execute `1` action.

| Target | A: `c19dc221` | B: `a1295caa` | C: `a1295caa` (caches off) |
|---|---:|---:|---:|
| `//core` | 0.85 s | 0.99 s | 1.35 s |
| `//app/ui-components:ui_components` | 0.35 s | 0.40 s | 0.73 s |
| `//app/shared` | 0.37 s | 0.40 s | 0.76 s |
| `//app/desktopApp` | 0.34 s | 0.39 s | 0.78 s |
| `//backend` | 0.34 s | 0.40 s | 0.79 s |
| `//app/androidApp` | 0.59 s | 0.62 s | 1.14 s |
| `//app/iosApp:KotlinConf` | 0.41 s | 0.60 s | 0.86 s |
| `//app/shared:tests_ios` | 0.39 s | 0.50 s | 0.82 s |

## Incremental builds across edit scopes

In `6c3ed718`, ABI jars and header klibs avoided recompiling JVM, Android, and Kotlin/Native `.klib`
dependents on ABI-preserving edits, but every iOS edit still paid ~100–225 s in `KotlinNativeLink`
(and any edit in `app/shared`, or any public ABI change in `core`, paid both klib compilation and a
full uncached relink). Static caches speed up **all four** incremental edit classes on iOS, with two
distinct cache-avoidance tiers inside `core` depending on whether `<name>.kncache_abi` (`ir/` and
`bin/bitcode_deps`) stays unchanged:

### 1. Function-body edit in `core` using already-referenced declarations (`SharedModel.kt`: `Score.fromValue`)

Modifying the non-inline body of `Score.fromValue(value: Int)` using only `Int` and `Score` keeps
**both** `core_native.header.klib` and `core_native.kncache_abi` byte-identical (verified by SHA-256).
Neither `shared_native.klib` nor `shared_native.kncache` rebuilds; only `core_native` klib,
`core_native.kncache`, `KotlinNativeLink`, and bundle relinking run.

| Target | A: `c19dc221` | B: `a1295caa` (caches + header klibs) | B with `header_klibs=false` | C: `a1295caa` (caches off) | Speedup (A → B) |
|---|---:|---:|---:|---:|---:|
| `//app/iosApp:KotlinConf` | 225.5 s (11) | **22.1 s** (12) | 34.5 s (14) | 200.4 s (11) | **10.2×** (−203.4 s) |
| `//app/shared:tests_ios` | 108.8 s (3) | **11.3 s** (12) | — | 99.7 s (3) | **9.6×** (−97.5 s) |

Disabling `experimental_native_header_klibs` while keeping static caches on (`34.5 s` vs `22.1 s`,
`+12.4 s`) confirms how `73246a89` composes with `6c3ed718`: without header klibs, dependents build
against `core_native.klib` and recompile both their `.klib` and `.kncache` on every `core` edit.

### 2. New private declaration or new external-file reference in `core` (`EventTimeZone.kt`)

Appending `private val buildBenchmarkTouch = <N>` to `EventTimeZone.kt` (the exact edit from the
`6c3ed718` benchmark, where `EventTimeZoneKt` already exists) keeps `core_jvm-kt.abi.jar` and
`core_native.header.klib` byte-identical, so JVM/Android dependents and `shared_native.klib` stay
cached. On Kotlin/Native, adding a top-level backing field / `kotlin.Int` reference changes
`core_native.kncache_abi`, so `shared_native.kncache` rebuilds (~12 s) while `ui_components_native`
and all 106 `@kmp_maven` `.kncache`s stay cached.

| Target | A: `c19dc221` | B: `a1295caa` (static caches on) | C: `a1295caa` (static caches off) | Speedup (A → B) |
|---|---:|---:|---:|---:|
| `//core` | 1.00 s (3) | 0.99 s (3) | 0.96 s (3) | ~1.0× |
| `//app/ui-components:ui_components` | 0.30 s (1) | 0.42 s (1) | 0.38 s (1) | no-op |
| `//app/shared` (JVM) | 0.75 s (2) | 0.86 s (2) | 0.84 s (2) | ~1.0× |
| `//app/desktopApp` | 0.82 s (4) | 0.88 s (4) | 0.81 s (4) | ~1.0× |
| `//backend` | 0.78 s (4) | 0.83 s (4) | 0.80 s (4) | ~1.0× |
| `//app/androidApp` | 6.90 s (17) | 7.19 s (17) | 6.60 s (17) | ~1.0× |
| `//app/iosApp:KotlinConf` | 203.7 s (3) | **32.9 s** (13) | 194.1 s (3) | **6.2×** (−170.8 s) |
| `//app/shared:tests_ios` | 100.1 s (3) | **21.5 s** (6) | 100.0 s (3) | **4.7×** (−78.6 s) |

*(In B, adding an unreferenced `private fun` in `EventTimeZone.kt` that calls `.trim()` from
`kotlin.text` shows the same `header.klib`-unchanged / `kncache_abi`-changed split: `26.0 s` on
`KotlinConf` and `19.6 s` on `tests_ios`.)*

### 3. Leaf private edit in `app/shared` (`ConferenceService.kt`)

Adding `private val buildBenchmarkTouch = <N>` inside `ConferenceService` touches the leaf KMP
module exported by `//app/iosApp:shared`. Previously this gained no iOS speedup from ABI jars or
header klibs. With static caches on, `shared_native.klib` and `shared_native.kncache` rebuild while
`core_native.kncache`, `ui_components_native.kncache`, all 106 `@kmp_maven` caches, and the system
cache stay cached (`shared_jvm-kt.abi.jar` also stays byte-identical on JVM, skipping `desktop_lib`).

| Target | A: `c19dc221` | B: `a1295caa` (static caches on) | C: `a1295caa` (static caches off) | Speedup (A → B) |
|---|---:|---:|---:|---:|
| `//app/desktopApp` | 5.16 s (4) | 5.60 s (4) | 4.93 s (4) | ~1.0× |
| `//app/androidApp` | 13.49 s (16) | 15.04 s (16) | 12.42 s (16) | ~1.0× |
| `//app/iosApp:KotlinConf` | 203.7 s (11) | **33.5 s** (12) | 203.7 s (11) | **6.1×** (−170.3 s) |
| `//app/shared:tests_ios` | 106.7 s (11) | **25.4 s** (12) | 106.6 s (11) | **4.2×** (−81.3 s) |

### 4. Public ABI-changing declaration in `core` (`EventTimeZone.kt`: `val buildBenchmarkPublic<N>: Int`)

Adding a public property changes `core_jvm-kt.abi.jar`, `core_native.header.klib`, and
`core_native.kncache_abi`, so `shared_jvm`, `shared_native.klib`, and `shared_native.kncache` all
recompile. Even so, all **106 `@kmp_maven` `.kncache`s and the distribution system cache stay
cached**, keeping iOS rebuilds within 2–3 s of a leaf `app/shared` edit:

| Target | A: `c19dc221` | B: `a1295caa` (static caches on) | C: `a1295caa` (static caches off) | Speedup (A → B) |
|---|---:|---:|---:|---:|
| `//app/desktopApp` | 7.73 s (7) | 8.37 s (7) | 5.65 s (7) | ~1.0× |
| `//app/iosApp:KotlinConf` | 201.8 s (4) | **35.7 s** (8) | 202.1 s (4) | **5.7×** (−166.1 s) |
| `//app/shared:tests_ios` | 109.4 s (5) | **27.1 s** (8) | 109.6 s (5) | **4.0×** (−82.3 s) |

## Output and disk-size trade-offs

Static caches compile each library as a standalone debug unit without whole-program Kotlin/Native IR
dead-code elimination, growing the intermediate static archives (`2.04×` on `shared.framework/shared`,
`3.15×` on `libapp_shared_tests_ios_lib.a`) and storing `239.9 MiB` across the 111 `.kncache` trees
in `bazel-out`. Linking the app and XCTest Mach-O binaries with `-dead_strip` (`-Wl,-dead_strip`)
reclaims most unreferenced archive members in the final debug bundles, and `-c opt` release builds
bypass static caches completely:

| Artifact | A: `c19dc221` | C: `a1295caa` (caches off, `-dead_strip`) | B: `a1295caa` (caches on, `-dead_strip`) | Ratio (B / A) |
|---|---:|---:|---:|---:|
| `shared.framework/shared` (static archive) | 137.5 MiB (144,170,400 B) | 137.5 MiB (144,170,400 B) | 280.9 MiB (294,532,600 B) | 2.04× |
| `KotlinConf.app/KotlinConf` (Mach-O executable) | 64.5 MiB (67,636,080 B) | 62.2 MiB (65,227,104 B) | 75.2 MiB (78,817,312 B) | 1.17× (+10.7 MiB) |
| `KotlinConf.ipa` (simulator bundle) | 72.3 MiB (75,838,577 B) | 70.0 MiB (73,429,601 B) | 83.0 MiB (87,019,809 B) | 1.15× (+10.7 MiB) |
| `libapp_shared_tests_ios_lib.a` (static archive) | 88.4 MiB (92,661,256 B) | 88.4 MiB (92,661,256 B) | 278.4 MiB (291,912,552 B) | 3.15× |
| `tests_ios` bundle Mach-O (`-Wl,-dead_strip` in B) | 22.0 MiB (23,106,136 B) | 22.0 MiB (23,106,136 B) | 43.5 MiB (45,581,288 B) | 1.97× (+21.4 MiB) |
| `111` `.kncache` trees in `bazel-out` | 0 | 0 | 239.9 MiB (251,599,737 B) | — |
