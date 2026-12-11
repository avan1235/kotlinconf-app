# Building with Bazel

The repository is built with [Bazel](https://bazel.build) only, through the Kotlin Multiplatform rules
of rules_kotlin: there is no Gradle build, no Xcode project and no build script. The KMP rules live
on the `kmp` branch of [JetBrains/rules_kotlin](https://github.com/JetBrains/rules_kotlin/tree/kmp),
at the commit `MODULE.bazel` pins (see [rules_kotlin](#rules_kotlin)); they are not part of upstream
[bazel-contrib/rules_kotlin](https://github.com/bazel-contrib/rules_kotlin) yet. The platforms are the
JVM, Android and iOS; the web app and the admin panel UI of the backend, both Kotlin/JS, are not
built, see [Unsupported](#unsupported).

| Module              | Bazel targets                                                                 | Status      |
|---------------------|-------------------------------------------------------------------------------|-------------|
| `core`              | `//core` (alias), `//core:core_jvm`, `//core:core_android`, `//core:core_native`, `//core:core.fragments` | JVM, Android and iOS build |
| `backend`           | `//backend` (server, `bazel run`), `//backend:backend_deploy.jar` (runnable jar), `//backend:tests` (9 test classes) | builds, runs, tests pass |
| `app/ui-components` | `//app/ui-components:ui_components` (alias), `:ui_components_jvm`, `:ui_components_android`, `:ui_components_native`, `:ui_components.fragments`, `:ui_components_resources` (the `UiRes` resources) | JVM, Android and iOS (`ios_arm64`, `ios_simulator_arm64`) libraries build |
| `app/shared`        | `//app/shared` (alias), `//app/shared:shared_jvm`, `:shared_android`, `:shared_native`, `:shared.fragments`, `:shared_resources` (the `Res` resources), `//app/shared:tests` (`kt_multiplatform_test`: `:tests_jvm`, `:tests_android`, `:tests_ios`) | JVM, Android and iOS libraries build; JVM, Android and iOS simulator tests pass |
| `app/desktopApp`    | `//app/desktopApp` (the `kt_jvm_binary`, `bazel run`), `:desktop_lib`, `:desktop_resources` | builds and runs on macOS arm64 |
| `app/androidApp`    | `//app/androidApp` (the debug APK; `bazel mobile-install //app/androidApp` installs it incrementally), `:android_lib`, `:google_services` | APK builds, debug-signed; installs and runs on an emulator with `mobile-install` too |
| `app/iosApp`        | `//app/iosApp:KotlinConf` (the app, an `ios_application` of rules_apple), `:shared` (the Kotlin/Native framework), `:compose-resources`, `:ipa_test`, `:xcodeproj` | builds an IPA for the arm64 simulator and runs there; device build needs a provisioning profile |

## Prerequisites

- Bazel 9.3.1 ([Bazelisk](https://github.com/bazelbuild/bazelisk) reads `.bazelversion`).
- Nothing to check out besides the app: Bazel fetches rules_kotlin itself, from the commit of the
  `kmp` branch that `MODULE.bazel` pins (see [rules_kotlin](#rules_kotlin)). That commit has the rules
  this migration needs: `kt_multiplatform_library` along the default KMP hierarchy and named
  platform-set `aliases` (`platforms`, `aliases`, common `srcs`/`deps`/`exports`/`plugins`/`opts`/`resources`
  and `<attr>_<group, alias or platform>` lists inherited by each covered platform, with K2 fragments
  declared per targeted group and alias and refined by platform inclusion; a fragment has no deps,
  and the dexing aspect of `android_binary` and the mobile-install of rules_android follow each
  platform library's `deps`), the
  Kotlin/Native link dependencies pinned per release,
  `kt_native_framework.transitive_exports`, and the `kmp_maven` fixes (including
  `extra_dependencies`, dependency-only redirects and variant target naming).
- Bazel 8.5 or newer for the `kmp_maven` facts in `MODULE.bazel.lock` (the workspace pins Bazel
  9.3.1). The committed lockfile lets builds use the resolved Kotlin Multiplatform libraries
  without running the resolver. When an install's resolution inputs change, run
  `bazel mod deps --lockfile_mode=update`; rules_kotlin downloads its pinned
  [bazel-kmp-resolver](https://github.com/avan1235/bazel-kmp-resolver) release then.
- Network access when the repositories are first fetched (the build itself runs without network in
  the sandbox): the JDK 21 the compilers run on, the Kotlin compiler and the Kotlin/Native
  distribution with its LLVM, the Android SDK (platform 37, build-tools 37.0.0) and the NDK (r29)
  from `hermetic_android_toolchains` (no `ANDROID_HOME` is read; the SDK licenses are accepted by
  `--repo_env` flags in `.bazelrc`), the Firebase iOS SDK sources (a shallow Git clone, see
  [`app/iosApp`](#appiosapp)), and the Go SDK that gazelle of rules_swift_package_manager needs.
  The NDK is only there because `android_binary` needs a C++ toolchain for its Android split, the
  app has no native code. The committed `MODULE.bazel.lock` pins the module extension facts and the
  module graph. `rules_android_maven` is not pinned and may be rate-limited by the Maven
  mirrors on a cold fetch: retry.
- macOS with Xcode for the iOS targets (the Kotlin/Native linker uses its SDKs, rules_apple runs
  `actool`, `codesign` and `simctl`) and for the Swift Package Manager metadata of the Firebase
  package. On Linux `.bazelrc` deletes the `app/iosApp` package (`common:linux --deleted_packages`),
  so `bazel build //...` builds everything else; contributors without Xcode on a Mac pass
  `--deleted_packages=app/iosApp` themselves.
- `bazel run //app/desktopApp` and `bazel build //app/androidApp` use the pinned dependency
  lockfiles in the repository; no resolver run is needed while the lockfile is current.

## rules_kotlin

`MODULE.bazel` takes rules_kotlin, with its Kotlin Multiplatform rules and the `kmp_maven`
extension, from a commit of the `kmp` branch of
[JetBrains/rules_kotlin](https://github.com/JetBrains/rules_kotlin/tree/kmp) (`0c4bce02`), the
way the README of rules_kotlin installs an unreleased revision ("From HEAD (Bzlmod)"):

```starlark
bazel_dep(name = "rules_kotlin", version = "2.2.0")
archive_override(
    module_name = "rules_kotlin",
    urls = ["https://github.com/JetBrains/rules_kotlin/archive/<commit>.tar.gz"],
    strip_prefix = "rules_kotlin-<commit>",
    integrity = "sha256-<base64 of the sha256 of the archive>",
)
```

The override is the only rules_kotlin pin: a clean clone and CI fetch the same GitHub archive, Bazel
rejects it when its content does not match `integrity`, and the repository cache
(`repository-cache: true` in CI) keeps it under that hash. The archive holds the committed files of
the commit only. The commit pins bazel-kmp-resolver 0.5.0 and its per-host sha256 values. The
`kmp_maven` extension downloads and runs that resolver only when the lockfile has no facts for an
install or its resolution inputs changed.

### Kotlin Build Tools API

Every Kotlin compilation in the workspace runs through the Kotlin Build Tools API:

- `build --@rules_kotlin//kotlin/settings:experimental_build_tools_api=true` in `.bazelrc` switches
  the JVM and Android `KotlinCompile` multiplex worker from `K2JVMCompiler` to
  `JvmCompilationOperation` (`kotlin-build-tools-impl` + `kotlin-compiler-embeddable` +
  `jvm-abi-gen` in a cached isolated classloader).
- `experimental_native_build_tools_api` is on by default in rules_kotlin (`0c4bce02`): every
  `kt_native_library` compiles its `.klib` (and `.header.klib`) through
  `NativeKlibCompilationOperation` in-process on Kotlin/Native `2.5.20-dev-7220` (`konan_launcher`
  with `SharedApiClassesClassLoader`, producing byte-identical klibs to `konanc`; pass
  `--@rules_kotlin//kotlin/settings:experimental_native_build_tools_api=false` to invoke `konanc`
  on the command line). Every supported Kotlin/Native release in rules_kotlin provides the Build
  Tools API (`2.5.20-dev-4986` or newer). Framework links (`//app/iosApp:shared`) still run
  `konanc`, as the Build Tools API has no link operation yet.
- `build --@rules_kotlin//kotlin/settings:experimental_native_persistent_workers=true` in
  `.bazelrc` runs Kotlin/Native klib compilations and static cache actions in persistent
  `KonanLauncher` workers so the compiler stays loaded across actions (links stay standalone
  processes). Workers run in the execroot unless `--worker_sandboxing` is passed.

### Compilation avoidance

A library whose declarations stay the same does not recompile its dependents (the
[`CompileAvoidance.md`](https://github.com/JetBrains/rules_kotlin/blob/kmp/CompileAvoidance.md) of
rules_kotlin):

- `experimental_use_abi_jars = True` of `//:kotlin_toolchain` makes every JVM and Android library —
  the multiplatform ones (`core_jvm`, `shared_jvm`, `core_android`, ...) and the standalone
  `kt_jvm_library` and `kt_android_library` targets (`//backend`, `//app/desktopApp`,
  `//app/androidApp`, the tests) — write an ABI jar (`<name>-kt.abi.jar`: the class files without
  method bodies, internal declarations kept), and its dependents compile against it. The tests that
  list a library in `associates` still see its internal declarations.
- `build --@rules_kotlin//kotlin/settings:experimental_native_header_klibs=true` in `.bazelrc`
  makes every `kt_native_library` write a header klib (`<name>.header.klib`) in the same compilation,
  and the Kotlin/Native compilations of its dependents read it.
- `build --@rules_kotlin//kotlin/settings:experimental_native_static_caches=true` in `.bazelrc`
  makes every `kt_native_library` and `kt_klib_import` (`@kmp_maven`) below a Kotlin/Native link
  compile its klib once into a static cache (`<name>.kncache` and `<name>.kncache_abi`), and debug
  links (`//app/iosApp:shared` without `-c opt`, `//app/shared:tests_ios_lib`) read those caches and
  the Kotlin/Native distribution's system cache (`klib/cache/<target>-gSTATIC-system`, present on
  macOS arm64 for `macos_arm64`, `ios_arm64` and `ios_simulator_arm64`) instead of compiling every
  klib again. Links still read full klibs, so the framework or test library still relinks after an
  edit to a library it links and that library's `.kncache` rebuilds, while `@kmp_maven` caches stay
  cached across app edits and a dependent's `.kncache` stays cached when the edited library's header
  klib and `.kncache_abi` (the external files its code references) stay the same. A cached
  `kt_native_xctest_library` adds `-Wl,-dead_strip` to its test bundle link so unused wrappers in
  the distribution's platform caches do not pull unlinked system symbols into
  `//app/shared:tests_ios` (`//app/iosApp:KotlinConf` passes `-dead_strip` in `linkopts` for the
  same reason on KMPNotifier's cinterop cache).
- `build --@rules_kotlin//kotlin/settings:experimental_native_optimized_static_caches=true` in
  `.bazelrc` extends static caching to `-opt` links (`//app/iosApp:shared` under `-c opt`): each
  library compiles an optimized static cache on demand and the `-opt` link reuses those caches and
  the distribution's optimized system cache instead of compiling every klib from scratch. This
  trades away cross-library optimization (larger and potentially slightly slower `-c opt`
  framework); pass `--@rules_kotlin//kotlin/settings:experimental_native_optimized_static_caches=false`
  when full cross-library optimization is needed.
- Kotlin/Native links fail by default on unresolved declarations
  (`experimental_native_partial_linkage=error`), duplicate top-level declarations
  (`experimental_native_duplicate_declarations=error`), and duplicate klib `unique_name`s. Links
  that opt into tolerating duplicate declarations or duplicate `unique_name`s skip static caches,
  and passing cache-flavor options in `link_opts` on a cached link fails at analysis unless the link
  is tagged `kt_native_static_cache_incompatible`.

The body of a function that is not `inline` and a new private declaration keep both the ABI jar and
the header klib the same; an internal or public signature, a `const val`, a default argument or the
body of an `inline` function change them. In a file with an `inline` function, any edit that changes
the length of the file changes the header klib: keep `inline` functions in files of their own. A
header klib leaves out the private subclasses of a public sealed type, so a `when` without `else`
over it in a dependent compiles and fails at run time; a build with the setting off rejects it, so
run `bazel test //... --@rules_kotlin//kotlin/settings:experimental_native_header_klibs=false` too
when changing a sealed hierarchy. A target that the ABI plugin breaks takes the tag
`kt_abi_plugin_incompatible`, a `kt_native_library` whose compiler plugins break
`-Xheader-klib-path` (it is experimental, upstream tried it only with kotlinx.serialization) takes
`kt_native_header_klib_incompatible` (its dependents then compile against the full jar or klib), and
`kt_native_static_cache_incompatible` turns static caches off on a `kt_native_library` or
`kt_klib_import` (and the libraries above it) or on a link target (compiling its klibs without
caches; native binaries also grow in size when linked from static caches).

### Local checkout of rules_kotlin

To work on the rules together with the app, clone the `kmp` branch next to the app
(`../rules_kotlin`) and build with the `local_rules_kotlin` config of `.bazelrc`, which replaces the
archive with that directory (`--override_module`):

```sh
git clone -b kmp https://github.com/JetBrains/rules_kotlin.git ../rules_kotlin
bazel build --config=local_rules_kotlin //...
bazel mod show_repo --config=local_rules_kotlin rules_kotlin   # prints the local path
```

or turn it on for every command with a `common --config=local_rules_kotlin` line in `user.bazelrc`
(git-ignored, imported by `.bazelrc`). The path of the config is relative, and Bazel resolves it
against the current directory, so run Bazel from the root of the workspace with it; for another
directory, or to run Bazel from a subdirectory, put
`common --override_module=rules_kotlin=/absolute/path/to/rules_kotlin` in `user.bazelrc` instead
(`%workspace%/../rules_kotlin` does not work: Bazel normalizes the `..` away together with
`%workspace%`). The override is opt-in: without it the build uses the pinned commit, as CI does, so
a change of the rules reaches the app only once it is pushed to the `kmp` branch and the pin is
moved to it.

### Updating rules_kotlin

1. Take the commit from the `kmp` branch:
   `git ls-remote https://github.com/JetBrains/rules_kotlin.git refs/heads/kmp` prints its head.
2. Put the commit into the URL and the `strip_prefix` of the `archive_override` in `MODULE.bazel`.
3. Compute the integrity of the archive and set `integrity` to `sha256-` followed by the output:

   ```sh
   curl -fsSL https://github.com/JetBrains/rules_kotlin/archive/<commit>.tar.gz \
       | openssl dgst -sha256 -binary | openssl base64 -A
   ```

4. `bazel mod show_repo rules_kotlin` prints the new URL. If the new commit pins a different
   bazel-kmp-resolver release, update the resolved libraries with
   `bazel mod deps --lockfile_mode=update` and commit `MODULE.bazel.lock` together with
   `MODULE.bazel`. Then build and test with `bazel build //...` and `bazel test //...`.

Never guess or hand-edit the integrity: compute it from the downloaded archive. GitHub does not
promise that the archives it generates stay byte-identical, so if the fetch of an unchanged pin
ever fails with an integrity mismatch, confirm the commit with `git ls-remote`, download the archive
again and recompute the value.

## Continuous integration

`.github/workflows/build-all.yml` runs `bazel build //...` and `bazel test //...` on Linux and macOS
(with the iOS app and its bundle test on macOS), builds the backend deploy jar on Linux and uploads
the APK, the IPA and the backend deploy jar. It checks out the app alone, at the root of the
workspace: Bazel fetches rules_kotlin from the commit `MODULE.bazel` pins (see
[rules_kotlin](#rules_kotlin)), so the workflow needs no second checkout and no token. The committed
`MODULE.bazel.lock` keeps the KMP libraries resolved without downloading the resolver during a
normal build. A green remote run is not claimed: the
build was checked locally against the pinned archive. The syntax is checked with
`actionlint .github/workflows/*.yml`.

## Commands

```sh
bazel build //core:core_jvm                                   # the JVM variant of a module
bazel build //core:core_android --platforms=//:arm64-v8a  # its Android variant
bazel build //core:core_native \
    --platforms=@rules_kotlin//kotlin/native/platforms:ios_simulator_arm64   # its iOS klib
bazel run //app/shared:shared.fragments                       # its derived K2 fragment graph
```

The alias of a module (`//core`) selects the variant of its consumer: the klib under a
Kotlin/Native rule, the Android library on an Android platform, the JVM library otherwise. It
selects the klib on `@rules_kotlin//kotlin/native/platforms:native`, so a Kotlin/Native consumer
for a konan target the module does not list finds the klib incompatible (and `//...` skips it)
instead of getting the JVM library and failing on a missing `JavaInfo`.
`<name>.fragments` (`//core:core.fragments`, `//app/ui-components:ui_components.fragments`,
`//app/shared:shared.fragments`) prints the derived fragments, their `refines` edges, their
`platforms` and their `srcs` without compiling or fetching platform toolchains.

```sh
bazel run //app/desktopApp                          # the Compose desktop app
bazel build //app/androidApp                        # the debug APK
bazel mobile-install //app/androidApp --adb="$ANDROID_HOME/platform-tools/adb"  # install (incrementally) and start it on the connected device/emulator
bazel run //backend -- -port=8081                   # the Ktor server
bazel build //app/iosApp:KotlinConf                 # the iOS app (IPA, arm64 simulator)
bazel run //app/iosApp:KotlinConf                   # install and launch it in the booted simulator
```

The APK is written to the output directory of the Android configuration, which `bazel cquery
--output=files //app/androidApp` prints (`bazel-out/<host>-fastbuild-ST-<hash>/bin/app/androidApp/androidApp.apk`):
`android_binary` builds itself for `--android_platforms`, so `bazel-bin/` points there only right
after a build of `//app/androidApp` alone; after `bazel build //...` it points to the host
configuration, where `bazel-bin/app/androidApp/androidApp.apk` is missing or stale. `mobile-install`
(and `cquery`) always find the current one.

```sh
bazel build //...     # everything the host builds: the JVM libraries, the backend, the tools, the APK; on macOS also the iOS app (KotlinConf.ipa)
bazel test //...      # the backend, app/shared (JVM, Android, and on macOS iOS simulator), resources-generator and google-services tests; on macOS also the IPA test of the iOS app
```

The whole-repository build skips the targets of the other platforms as incompatible rather than
failing on them, so it is the gate to run on a change; it does include the apps, because
`android_binary` and `ios_application` build themselves and their dependencies for
`--android_platforms` and `--ios_multi_cpus` whatever the platform of the build (the APK takes about
90 s after a change to the Android toolchain, a few seconds otherwise):

- the Android libraries (`core_android`, `ui_components_android`, `shared_android`) select
  `target_compatible_with` on `@rules_kotlin//kotlin/settings:android`: they are only meaningful for
  an Android consumer (on `@platforms//os:android` under `android_binary`, or in rules_android's
  host hybrid mode under `kt_android_local_test`), where the `@kmp_maven` aliases select the Android
  variants (Compose, Coil); on a plain host build they would get the desktop ones, and the
  Android-only dependencies of `app/shared` (AndroidSVG, `preference-ktx`, `metrox-android`) have no
  other variant at all. `android_binary` builds them for `//:arm64-v8a` (`--android_platforms` in
  `.bazelrc`), `tests_android` builds them on the host in hybrid mode, and an explicit
  `--platforms=//:arm64-v8a` builds them too;
- the native libraries of the multiplatform modules (`core_native`, `ui_components_native`,
  `shared_native`) are compatible with the iOS platforms alone (a fragment target has no `deps`),
  so a host build of a package skips them and never resolves their iOS-only dependencies (Ktor's
  Darwin engine) for the JVM; `//app/iosApp:KotlinConf` builds them under its own transition to
  the simulator platform;
- on macOS, `//...` therefore includes `//app/iosApp:KotlinConf` and `bazel test //...` its
  `:ipa_test` as well as `//app/shared:tests_ios` (18 test targets in all): the first build of the
  IPA takes about five minutes (the Firebase compile and the link of the Kotlin/Native framework,
  see [`app/iosApp`](#appiosapp)), a warm one a few seconds. On Linux the `app/iosApp` package is
  deleted (`common:linux --deleted_packages` in `.bazelrc`), and `//app/shared:tests_ios` is skipped
  as incompatible, so `//...` has no iOS target there (16 test targets); a Mac without Xcode passes
  `--deleted_packages=app/iosApp` itself.

A clean rebuild (`bazel clean --expunge`, then `bazel build //...` and `bazel test //...` with no
`user.bazelrc` and the committed `MODULE.bazel.lock`, against the pinned rules_kotlin archive) takes
about 10 minutes on an M-series Mac when the downloads are already in Bazel's repository cache
(`~/Library/Caches/bazel/_bazel_<user>/cache/repos/v1`, which `--expunge` keeps): 5,700 actions in
all, of which the module resolution, the tools of rules_kotlin, `core`, `backend` and the JVM
libraries take the first minutes, the APK (the Go SDK the Android tools are built with, the SDK and
NDK repositories) is ready after about seven, and the IPA is the critical path (the Kotlin/Native
compile and link of the framework, the Firebase compile) at about ten; then seven seconds for the
16 tests. A build does not touch the pinned files (`MODULE.bazel.lock`, `maven_install.json`,
`app/iosApp/Package.resolved`), and no build or test fetches the resolver while the lockfile is
current. Without the repository cache, add the download time of the toolchains listed under
[Prerequisites](#prerequisites).

Build the iOS variants by naming them, as below: a wildcard under `--platforms=…:ios_simulator_arm64`
also picks the `kt_jvm_test`s, which have no Java runtime toolchain for an iOS platform.

### Backend

```sh
bazel run //backend -- -port=8081                   # the Ktor server (EngineMain), as :backend:run
bazel test //backend:tests --test_output=errors     # one target per test class, 49 tests
bazel test //backend:MapsApiTest                    # a single class
```

`application.yaml` and the other main resources are on the classpath of the binary; the settings
come from the environment as under Gradle (`DB0_*`, `ADMIN_SECRET`, `CONFERENCE_BASE_URL`), and the
server falls back to a file-based H2 database (`kotlinconfg`, in the runfiles directory under
`bazel run`) without `DB0_HOST`. Each test class is its own
`kt_jvm_test` (compiled and cached independently, 60 s timeout, run in parallel); it is
an associate of the backend library, so it sees its `internal` declarations as the Gradle test
source set does, and its resources shadow the main ones of the same path. `ApiTest` and
`YearBasedApiTest` are tagged `requires-network`: they read the live Sessionize API (the conference
of the current year is synchronized from it), which the sandbox otherwise blocks. Not ported from
Gradle: the Jib container image, the Power Assert plugin (assertion messages only) and the admin
panel SPA the Gradle build copied into the resources under `admin/`, so `/admin` answers 404 (see
[Unsupported](#unsupported)).

### Compose Multiplatform resources

The Compose Gradle plugin turns the `composeResources/` directory of a module into the `Res` class
with its accessors (`Res.drawable.icon`, `Res.string.title`, ...), the `allXxxResources` collectors
and the resource tree the runtime library (`components-resources`) reads. The repo-local macro
`compose_resources` of `//bazel:compose_resources.bzl` does the same at build time with the
generator `//bazel/compose_resources:generator`, a port of the plugin's resource tasks whose output is
byte-identical to the Gradle one (it was checked against the output of the Compose Gradle plugin for
`app/shared` and `app/ui-components` while the Gradle build existed). Nothing generated is committed.

```sh
bazel build //app/shared:shared_resources //app/ui-components:ui_components_resources \
    //app/desktopApp:desktop_resources                  # the generated sources and resource trees
bazel test //bazel/compose_resources/tests:tests         # the generator and the JVM lookup
```

A `compose_resources(name, package, resources_dir, srcs, res_class, public, source_set,
multiplatform, actual_srcs)` target (Gradle's `packageOfResClass`, `nameOfResClass`,
`publicResClass`) has a fixed set of outputs, so the Kotlin rules take them as sources without
knowing the resources:

- `<name>_common_srcs` — `<Res>.kt`, one accessor file per resource type
  (`Drawable.<sourceSet>.kt`, `String.<sourceSet>.kt`, `StringArray...`, `Plurals...`, `Font...`)
  and the collectors: `ExpectResourceCollectors.kt` in a multiplatform module
  (`multiplatform = True`, the default), `ResourceCollectors.kt` with plain declarations in a
  JVM-only one like the desktop app (`multiplatform = False`, `source_set = "main"`);
- `<name>_platform_srcs` (multiplatform only) — `ActualResourceCollectors.kt`, the same `actual`
  declarations for every platform, and `<name>_<qualifier>_srcs` for each `actual_srcs` entry —
  distinct filegroup labels over `ActualResourceCollectors.kt` when a module partitions its
  platforms below `common` across disjoint qualifiers;
- `<name>_jar` — the prepared tree as a jar, for `resource_jars` of the JVM library;
- `<name>_files` — the prepared tree as files under `<name>/resources/`, for the Android assets
  (`assets = [":<name>_files"], assets_dir = "<name>/resources"`);
- the `ComposeResourcesInfo` provider of the target itself, which `compose_resources_bundle(name,
  deps)` of the same file turns into the `compose-resources` directory of an iOS app bundle: one
  directory with the trees of every module (`//app/iosApp:compose-resources`, see
  [`app/iosApp`](#appiosapp)); it fails on two modules with the same resource path.

The prepared tree keeps the layout the runtime expects, `composeResources/<package>/<dir>/<file>`:
the XML files of the `values*` directories become `<name>.<sourceSet>.cvr` files whose records the
accessors address by byte offset, every other file is copied. The wiring of a multiplatform module
lists `<name>_common_srcs` (the `Res` class, the accessors and the `expect` collectors) in the
`srcs` of the macro (the `common` fragment), `components-resources` in its `deps` (and its
`exports` when the resources are part of the module's API), and `ActualResourceCollectors.kt` in
disjoint qualifiers below `common` — `actual_srcs = ["android", "non_android"]` with
`<name>_android_srcs` in `srcs_android` and `<name>_non_android_srcs` in `srcs_non_android` of
`app/shared` and `app/ui-components`, so each branch compiles the `actual` collectors below the
`expect` ones of `common` without repeating a source label across incomparable qualifiers —;
`//bazel/compose_resources/tests` compiles the multiplatform fixture as a library of the JVM
platform alone (`fixture_lib`, with the `expect` collectors in the `common` fragment and
`:fixture_platform_srcs` in the `jvm` leaf) and a second fixture as a JVM-only module
(`fixture_single_lib`, `multiplatform = False`), and resolves strings (by locale), drawables (by
theme), plurals, arrays and raw files through the runtime from the jar. The lookup test runs with
the desktop variant of the runtime and the Skiko native library of the host (`@maven_kotlinconf`),
which the runtime reads the system theme through.

## Toolchain and compiler plugins

rules_kotlin pins two Kotlin compiler versions while the Kotlin/Native Build Tools API has not
reached a stable Kotlin release yet:

- **2.4.21** on the JVM and Android toolchain (`KOTLIN` in `MODULE.bazel`, used for the Compose
  compiler plugin, `kotlin-stdlib` and `kotlin-test`);
- **2.5.20-dev-7220** on Kotlin/Native (`KOTLIN_NATIVE` in `MODULE.bazel`, the default of
  `kotlin_native` in rules_kotlin `0c4bce02`; rules_kotlin requires a Kotlin/Native release with the
  Build Tools API, `2.5.20-dev-4986` or newer).

Because compiler plugins execute inside the compiler of each platform, the root `BUILD.bazel`
declares the JVM/Android plugins (`plugins` / `plugins_jvm` / `plugins_android`) alongside their
Kotlin/Native counterparts (`plugins_native`):

- `//:serialization_plugin` and `//:serialization_native_plugin` — kotlinx.serialization, bundled
  with the JVM toolchain for 2.4.21 and fetched via `http_file` from the Kotlin dev Maven repository
  for `2.5.20-dev-7220`;
- `//:compose_plugin` and `//:compose_native_plugin` — the Compose compiler of 2.4.21
  (`@maven_kotlinconf`) and of `2.5.20-dev-7220` (`http_file` from the Kotlin dev Maven repository);
- `//:metro_plugin` and `//:metro_native_plugin` — Metro (1.6.1), with the options the Metro Gradle
  plugin sends by default for Kotlin 2.4 where they differ from the defaults of the compiler plugin
  itself: `contributes-as-inject=true` (the `@ContributesIntoMap` ViewModels and
  `@ContributesBinding` storages of `app/shared` have no `@Inject`, so without it the compiler
  rejects them), `enable-top-level-function-injection=true` and
  `generate-contribution-hints-in-fir=true`. Metro 1.6.1 ships compatibility shims up to
  `2.5.20-dev-6103`; `//bazel:metro_compat.bzl` (`metro_native_compiler_jar`, tested by
  `//bazel/metro_compat/tests:adapter_test`) adapts a copy of the Metro compiler jar for the
  internal FIR/IR/diagnostic symbol moves and signature changes between `2.5.20-dev-6103` and
  `2.5.20-dev-7220` so `//:metro_native_plugin` runs inside Kotlin/Native while JVM and Android use
  the unmodified jar. Metro comes before the Compose compiler in each platform's plugin list
  (`-Xcompiler-plugin-order`).

## Dependencies

The Kotlin Multiplatform resolution and the JVM-only libraries are pinned separately:

- `MODULE.bazel.lock` — the resolved Kotlin Multiplatform libraries of `kmp_maven.install` in
  `MODULE.bazel`, for the JVM, Android, `ios_arm64` and `ios_simulator_arm64`. Bazel 8.5 or newer
  stores the resolution as facts in this lockfile; commit it with `MODULE.bazel`. A library is
  `@kmp_maven//:<group>_<artifact>` (dots and dashes as underscores), an alias that selects the
  variant like the module aliases do. After changing an install's `artifacts`, `repositories`,
  `platforms`, `substitutions` or `ignore_published_checksums`, or after rules_kotlin changes its
  resolver release, run `bazel mod deps --lockfile_mode=update` and commit the updated lockfile.
  `extra_dependencies`, `excluded_artifacts` and `fetch_sources` are applied to the resolved
  libraries and do not require resolving them again.
- `maven_install.json` — the JVM-only libraries (`maven.install`, hub `@maven_kotlinconf`): the
  compiler plugin jars, the backend stack and its test libraries, the desktop variants of the Compose
  resources runtime and its dependencies (`components-resources-desktop`, for the desktop app and
  the tests of the resources generator) with the Skiko native library of the host, and the desktop
  runtime (`desktop-jvm` and `kotlinx-coroutines-swing`). List a Kotlin Multiplatform library (Ktor,
  Koin, coroutines, the Compose libraries) by its `-jvm` or `-desktop` artifact: the POM of the root
  artifact has no dependencies, so the resolution would stop there. Pin again with
  `REPIN=1 bazel run @maven_kotlinconf//:pin`.

The Compose libraries needed by `app/ui-components` and `app/shared` are pinned in
`MODULE.bazel.lock`, including `components-resources`, for the JVM, Android and the two iOS
targets. Resolving them required four fixes released in bazel-kmp-resolver 0.4.0 (and the matching
one in rules_kotlin): requests with and without `<type>aar</type>` collapse to one dependency
per scope, AndroidX samples source jars do not displace the library source jar, a KMP umbrella
requested as an AAR does not replace its Android platform-specific variant, and a variant without
artifact is kept as a `redirect` to its dependencies. The last one mattered on Android with Compose
1.11, whose `org.jetbrains.compose.*` libraries published their Android variants as dependency-only
redirects to the `androidx.compose.*` ones, so without it their aliases had no Android branch and
fell back to the desktop jars and Skiko. Compose 1.12.1 ships an Android AAR per library again
(`runtime-android`, `foundation-android`, …, each exporting its `androidx.compose.*` counterpart),
so the resolution now has five redirects only: the JetBrains `savedstate`, `savedstate-compose` and
`navigationevent-compose` umbrellas on Android (an `android_library` exporting the AndroidX
libraries), `savedstate` on the JVM (a `kt_jvm_library` without sources) and `kotlin-stdlib-common`
to `kotlin-stdlib`. To check what an Android build gets:

```shell
bazel cquery --platforms=//:arm64-v8a 'deps(@kmp_maven//:org_jetbrains_compose_foundation_foundation, 3)'
```

lists the `org.jetbrains.compose.*-android` and `androidx.compose.*-android` AARs, no `-desktop` jar
and no `skiko`. The dependencies of `app/ui-components` (Coil, lifecycle compose, the Markdown
renderer, the OkHttp and Darwin Ktor engines) and of `app/shared` (the Metro runtime and `metrox-*`,
the Ktor client, navigation3, AboutLibraries, the settings libraries and their test double,
KMPNotifier, Okio, …) are pinned as well: 44 coordinates, 228 libraries. The variant targets of the
hub are `<lib>.jvm`, `<lib>.android`, `<lib>.native` and `<lib>.<konan target>` (a `.` never occurs
in a library name), after a fifth rules_kotlin change: with `_android` suffixes, the Android variant
of the `androidx.datastore:datastore-preferences` umbrella and the alias of the distinct
`datastore-preferences-android` library (both in the graph through KMPNotifier's Firebase
dependency) named the same target.

### `app/ui-components`

`//app/ui-components:ui_components` is a `kt_multiplatform_library` for `jvm`, `android`,
`ios_arm64` and `ios_simulator_arm64` along the default KMP hierarchy and the alias
`non_android = ["jvm", "ios_arm64", "ios_simulator_arm64"]`, with `//:compose_plugin` in
`plugins_jvm` and `plugins_android` and `//:compose_native_plugin` in `plugins_native`, the common
dependencies in `deps` and `exports`, the Ktor engines in `deps_jvm`, `deps_android` and
`deps_ios`, and the fragments declared per targeted group, alias and platform leaf — the `srcs` of
the macro (`src/commonMain` plus the generated `UiRes` accessors and `expect` collectors) are the
fragment `common`; `src/nonAndroidMain` (the `actual` theme switch of the platforms without a
`Configuration`) plus `:ui_components_resources_non_android_srcs` in `srcs_non_android` are the
fragment `non_android`, refining `common`; and `src/androidMain` plus
`:ui_components_resources_android_srcs` in `srcs_android` are the leaf `android` (refining
`common`), while the leaves of the JVM and the iOS targets are empty (refining `non_android`); the
former `src/webMain` was removed with the web app
(see [Unsupported](#unsupported)). The resources are packaged per platform the way the Compose
runtime reads them:

- JVM: the `ui_components_resources` jar in `resource_jars` (`composeResources/<package>/…` on the
  classpath);
- Android: `assets` with `assets_dir`, so the AAR has
  `assets/composeResources/org.jetbrains.kotlinconf.ui.generated.resources/…` (check with
  `bazel build --platforms=//:arm64-v8a //app/ui-components:ui_components_android.aar`);
- iOS: the klib only holds the code; the `composeResources` tree goes into the `compose-resources`
  directory of the app bundle through `//app/iosApp:compose-resources`, which rules_apple packs into
  the app (see [`app/iosApp`](#appiosapp)).

```shell
bazel build //app/ui-components:ui_components_jvm
bazel build --platforms=//:arm64-v8a //app/ui-components:ui_components_android
bazel build --platforms=@rules_kotlin//kotlin/native/platforms:ios_simulator_arm64 //app/ui-components:ui_components_native
bazel run //app/ui-components:ui_components.fragments
```

Two generic fixes in rules_kotlin came out of it: `kt_jvm_import` accepts any `JavaInfo` in
`exports` (Ktor's OkHttp engine exports OkHttp, an `aar_import` on Android); and an `aar_import` of
the hub exports the imports a redirect stands for, as `aar_import.exports` only takes imports (Coil
exports the Compose foundation redirect).

### `app/shared`

`//app/shared:shared` is a `kt_multiplatform_library` for `jvm`, `android`, `ios_arm64` and
`ios_simulator_arm64` with the Metro, Compose and serialization plugins in `plugins_jvm`,
`plugins_android` and `plugins_native`, the same shape as `ui-components`:

- the sources are passed along the hierarchy and the `non_android` alias (`COMMON + NON_WEB` in
  `srcs`, `NON_ANDROID + :shared_resources_non_android_srcs` in `srcs_non_android`, `IOS` in
  `srcs_ios`, `JVM` in `srcs_jvm`, and `ANDROID + :shared_resources_android_srcs` in
  `srcs_android`), from which the macro declares the fragments: `src/commonMain`, the generated
  `Res` accessors (`expect` collectors) and `src/nonWebMain` are `common`; `src/nonAndroidMain`
  (the SVG decoder of the Skia platforms) and `:shared_resources_non_android_srcs` (`actual`
  collectors) are `non_android`, refining `common`; `src/iosMain` is `ios`, refining `non_android`;
  and `src/jvmMain` and `src/androidMain` + `:shared_resources_android_srcs` are the leaves `jvm`
  (refining `non_android`) and `android` (refining `common`), while the leaves of the iOS targets
  are empty (refining `ios`);
- `src/nonWebMain` (the Okio file storage `OkioAssetStorage` and the `BrowserIntegration` of the
  non-web platforms, with Okio as its dependency) keeps its Gradle name although the Bazel build
  has no web targets, so the sources stay where upstream has them. It is part of the `srcs` of the
  macro, so it merges into the `common` fragment, which is why `BrowserIntegration` is a plain
  composable of `commonMain` now and not an `expect` there with its `actual` in `nonWebMain`: an
  `expect` and its `actual` cannot live in one fragment. The Android library compiles
  `src/androidMain` and `:shared_resources_android_srcs` on top of `common`;
- the `api` dependencies of the former Gradle file (`//core`, `//app/ui-components:ui_components`,
  the Compose runtime, foundation, animation and `components-resources`, the Ktor logging, content
  negotiation and JSON serialization, KMPNotifier) are the `exports` of the macro (and part of its
  `deps`), and the `implementation` ones join them in its `deps` — concatenated down each
  platform's lineage before `deps_jvm`, `deps_android` and `deps_ios`, as a fragment has no deps
  and each platform compiles the sources it shares against its own `deps`, where the `@kmp_maven`
  aliases select its variants —; the Metro runtime, which the Metro Gradle plugin adds to
  `commonMain` itself, is listed explicitly;
- platform dependencies as in Gradle: the OkHttp engine and `slf4j-nop` in `deps_jvm`; the OkHttp
  engine, `metrox-android`, AndroidSVG and `preference-ktx` in `deps_android`, with
  `src/androidMain/AndroidManifest.xml` and `custom_package = "org.jetbrains.kotlinconf"` in
  `android`; the Darwin engine and `kotlinx-coroutines-core` in `deps_ios`;
- the resources as in `ui-components`: the `shared_resources` jar on the JVM classpath, Android assets
  under `assets/composeResources/org.jetbrains.kotlinconf.generated.resources/…` (strings in
  `values` and `values-de`, drawables, fonts and `files/aboutlibraries.json`);
- the former `src/webMain`, `src/jsMain` and `src/wasmJsMain` (the `WebAppGraph`, the browser
  storage) were removed with the web app (see [Unsupported](#unsupported)).

Metro generates the graphs of the platforms (`JvmAppGraph`, `IosAppGraph`; the Android one lives in
`app/androidApp`) and the `metro.hints` of the contributions, which the Android app's graph will
aggregate from the library.

The tests are a `kt_multiplatform_test` for `jvm`, `android` and `ios_simulator_arm64`:
`src/commonTest` (`ApplicationStorageImplMigrationTest`, 6 tests) for all three and `src/jvmTest`
(`OkioAssetStorageTest`, 4 tests) in `srcs_jvm`, with `multiplatform-settings-test` and
`kotlinx-coroutines-test` in `deps` and `kotlin-test-junit` + JUnit 4 in `deps_jvm` and
`deps_android` (Kotlin/Native bundles its own `kotlin.test`). The macro compiles the test sources
into a testonly `kt_multiplatform_library` (`tests_lib`: `tests_lib_jvm`, `tests_lib_android`,
`tests_lib_native`, each an associate of the corresponding `shared_*` library, plus
`tests_lib.fragments`) and runs them with source-free per-platform test targets:

- `tests_jvm` (`kt_jvm_test` running `tests_lib_jvm`): runs all 10 tests on the host JVM;
- `tests_android` (`kt_android_local_test` running `tests_lib_android`, `minSdkVersion` 28 for
  `metrox-android`): runs the 6 common tests on the host JVM in rules_android's host hybrid mode,
  where `@rules_kotlin//kotlin/settings:android` selects the Android variants of `core`,
  `ui-components`, `shared` and `@kmp_maven`;
- `tests_ios` (rules_apple's `ios_unit_test` over `tests_ios_lib`, a `kt_native_xctest_library`
  running `tests_lib_native` via `test_libraries`): runs the 6 common tests in the iOS simulator on
  macOS arm64 (`minimum_os_version = "16.0"`, skipped as incompatible on Linux), linking
  `@swiftpkg_firebase_ios_sdk//:FirebaseMessaging` with `-ObjC -lsqlite3` in `ios` for
  KMPNotifier's `FIRMessaging` reference (`kt_native_xctest_library` marks only the XCTest case
  `alwayslink`, so the Kotlin/Native `.a` archive links on demand without pulling Skiko's
  duplicate archive members into the test bundle, and adds `-Wl,-dead_strip` when linked against
  static caches).

```shell
bazel build //app/shared:shared_jvm
bazel test //app/shared:tests --test_output=errors
bazel build --platforms=//:arm64-v8a //app/shared:shared_android
bazel build --platforms=@rules_kotlin//kotlin/native/platforms:ios_simulator_arm64 //app/shared:shared_native
bazel run //app/shared:shared.fragments
bazel run //app/shared:tests_lib.fragments
```

`shared_native` is compatible with the configured konan targets alone (`konan_targets_compatibility`
in `kotlin/internal/kmp/multiplatform.bzl`), and the fragment targets (`shared_fragment_*`) carry
sources only (no `deps`), so `bazel build //app/shared/...` on the host skips `shared_native` and
never resolves its iOS-only dependencies as a JVM consumer.

### `app/desktopApp`

`//app/desktopApp` is the `kt_jvm_binary` of the Gradle `compose.desktop.application`
(`mainClass = "org.jetbrains.kotlinconf.MainKt"`); `bazel run //app/desktopApp` replaces the
former Gradle `hotRun` task, without the hot reload. Its library, `desktop_lib`,
compiles `src/main/kotlin` with the Compose and Metro plugins against `shared_jvm` and the JVM
variants of the `@kmp_maven` aliases, plus the two JVM-only pieces of `@maven_kotlinconf`:
`compose.desktop.currentOs` is
`org.jetbrains.compose.desktop:desktop-jvm` (the Compose for Desktop runtime, with `skiko-awt`) and
the Skiko native library of the host, `skiko-awt-runtime-macos-arm64`, a `runtime_deps` of the
binary; `kotlinx-coroutines-swing` is the Swing dispatcher. Another host needs its own
`skiko-awt-runtime-<os>-<arch>` there (the Linux x64 one is already pinned for the tests of the
resources generator). The resources of the module (`src/main/composeResources`, package
`org.jetbrains.kotlinconf.generated.resources.desktop`) are a JVM-only `compose_resources`
(`multiplatform = False`, `source_set = "main"`): plain collectors instead of expect/actual ones,
and the resource tree in `resource_jars`. Not ported: the `nativeDistributions` of the Compose
Gradle plugin (DMG/MSI/DEB packaging through `jpackage`, `packageUberJarForCurrentOS`) and Compose
Hot Reload (the former `hotRun` task); `kt_jvm_binary` yields the launcher script and its runfiles,
no single jar.

```shell
bazel run //app/desktopApp
```

The app starts, migrates its storage, loads the conference data and logs
`ConferenceService init successful`, with the strings, drawables and fonts of `Res` and `UiRes`
resolved from the jars.

### `app/androidApp`

`//app/androidApp` is the debug APK of the Gradle `assembleDebug`, built on the host too (see
[Commands](#commands) for where Bazel writes it), signed with the debug key of rules_android;
`bazel mobile-install //app/androidApp` (`--adb=<path to adb>` when adb is not on the PATH) installs
it on the connected device or emulator incrementally and starts it, through the mobile-install of
rules_android, with no script. Its dexing aspect dexes the targets it reaches through `deps`,
`exports` and `runtime_deps`: the deps of the Android libraries of the multiplatform modules are
their own `deps`, as a fragment has none (rules_kotlin, see `docs/kmp.md` there); the Android
platform is named `arm64-v8a` because mobile-install names the native-library directory of its
split APK after the platform. The `kt_android_library`
`android_lib` compiles `src/main/kotlin` (the activity, the application and the Metro
`AndroidAppGraph`, which aggregates the contributions of `app/shared`) with the Compose and Metro
plugins, `custom_package = "com.jetbrains.kotlinconf"` (the Gradle `namespace`), the resources of
`src/main/res` and the Android-only dependencies of the former Gradle file (`activity-compose`,
`core-splashscreen`, `metrox-android`, `metrox-viewmodel-compose`, `navigation3-ui`). The
`android_binary` takes the real `src/main/AndroidManifest.xml` with the `defaultConfig` as
`manifest_values` (`applicationId`, `minSdkVersion` 28, `targetSdkVersion` 37, `versionCode` 73,
`versionName` 40.0.5, the last two from `//:version.bzl`) and merges the manifests of the libraries into it (the receiver of
`app/shared`, which exports its manifest, the Firebase components of KMPNotifier). Details that
differ from the Gradle build, all in `app/androidApp/BUILD.bazel`:

- the library links its resources against a generated manifest with `<uses-sdk
  android:minSdkVersion="28"/>`: aapt2 rejects the `<adaptive-icon>` of the launcher icon below API
  26, and `android_library` has no `manifest_values` to tell it the minimum of the app;
- dexing is the incremental pipeline of rules_android (the default): each jar is desugared
  (`--min_sdk_version=23`, the floor of the dex/desugar aspect) and then dexed, so the Kotlin 2
  lambdas of Coil, the Markdown renderer, the settings library, … become ordinary bytecode instead
  of `invoke-custom`. The monolithic dexer (`incremental_dexing = 0`) never desugars (CompatDx
  hard-codes it off), so with it those libraries either fail to dex or, with a min API of 26+,
  reach the device as `invoke-custom` that the runtime rejects. Incremental dexing sees the Maven
  libraries of the common code because they are the `deps` of the Android library itself: the
  fragments it compiles have no deps of their own, each platform compiles the sources it shares
  against its own `deps`, and the dex aspect follows them. The published metadata of
  `com.mikepenz:multiplatform-markdown-renderer`
  omits Compose, which the desugar classpath check then misses: `kmp_maven.install(extra_dependencies
  = {…})` in `MODULE.bazel` adds the Compose libraries;
- rules_android strips the `uses-permission` elements of the library manifests before the merge
  unless `--merge_android_manifest_permissions` is set, which `.bazelrc` does: the APK then
  requests what the Gradle merge requests — `USE_EXACT_ALARM` and `SCHEDULE_EXACT_ALARM` of
  `app/shared`, `WAKE_LOCK` and `com.google.android.c2dm.permission.RECEIVE` of Firebase
  Messaging, `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` of `androidx.core` (check
  with `aapt2 dump permissions`);
- the app manifest sets `android:appComponentFactory` to Metro's `MetroAppComponentFactory` with
  `tools:replace`, which the Gradle manifest does not need: both the `metrox-android` and the
  `androidx.core` library manifests set the attribute, and rules_android merges the libraries in
  alphabetical order, so `androidx.core` comes first and the merger keeps its `CoreComponentFactory`
  with a warning ("automatically chose"), which cannot construct the constructor-injected
  `MainActivity`; with the declaration both builds produce the same manifest, and the Kotlin
  sources are the same as under Gradle;
- the Firebase resources of `google-services.json` (`google_app_id`, `google_api_key`,
  `gcm_defaultSenderId`, `project_id`, `google_storage_bucket`, …) are generated at build time by
  `//bazel:google_services.bzl` (`google_services_resources`, a port of the values of the Google
  Services Gradle plugin, tested by `//bazel/google_services/tests:generator_test`), so the JSON stays the only
  copy; the generated `values/google-services.xml` is not committed;
- the SDK is the hermetic one of `MODULE.bazel`, platform 37 and build-tools 37.0.0, the same
  `compileSdk` as Gradle (the APK reports `compileSdkVersion='37'`), so no local SDK is read; the
  NDK r29 is registered only because the Android split of `android_binary` needs a C++ toolchain.

Not ported, the release build type: `isMinifyEnabled` with `proguard-rules.pro` (the APK is the
debug variant, unshrunk, debuggable and debug-signed; a release needs `proguard_specs` and a
signing step of its own, `apksigner` with the release key), `debugImplementation(compose.ui.tooling)`
(the Android Studio preview tooling), the `packaging` excludes of `/META-INF/{AL2.0,LGPL2.1}` (nothing
to exclude: the Bazel APK has no such entries), the instrumentation runner (no Android tests in the
module) and the Google Analytics `global_tracker.xml` of the Google Services plugin (not used).

```shell
bazel build //app/androidApp
APK=$(bazel cquery --output=files //app/androidApp 2>/dev/null | grep '\.apk$' | grep -v unsigned)
$(bazel info output_base)/external/hermetic_android_toolchains++android+androidsdk_darwin/build-tools/darwin/37.0.0/aapt2 \
    dump badging "$APK"                # package, versions, permissions, launchable activity
adb install -r "$APK"                   # or: bazel mobile-install //app/androidApp --adb="$ANDROID_HOME/platform-tools/adb"
adb shell am start -W -n com.jetbrains.kotlinconf/org.jetbrains.kotlinconf.android.MainActivity
```

On an emulator (API 37, arm64) the app starts in about a second, shows the privacy notice and the
notification settings of the first launch, asks for the notification permission and then shows the
schedule with the conference data; the process stays alive. Nothing of the shared code is in
`logcat` (the `ConferenceService` messages the desktop app prints, for instance): on Android the
logger is a no-op unless the remote `debugLogging` flag is set (`AppInit.kt`), so the signals are
`adb shell pidof com.jetbrains.kotlinconf` and the resumed activity in `dumpsys activity`.

### `app/iosApp`

The iOS app is built by rules_apple, in `app/iosApp/BUILD.bazel`; there is no Xcode project in the
repository and no script or build phase involved:

- `//app/iosApp:shared` — the static framework `shared` of `app/shared`, a `kt_native_framework`
  with `exports = ["//app/shared"]` and `transitive_exports = False`: the whole dependency closure is
  linked in, but only the API of `app/shared` is in `Headers/shared.h` (`SharedMain_iosKt`, the
  notification handlers, …); with the transitive `api` exports of the module (Compose, Ktor) the
  Objective-C header would be huge. `-c opt` links it with `-opt` (several times slower, and
  bypassing static caches), the default compilation mode gives the debug framework linked from
  `.kncache` static caches. The `framework_files` output group of the target
  feeds an `apple_static_framework_import` (`:shared_import`), which the Swift library depends on.
- `:KotlinConf_lib` — a `swift_library` of `iosApp/*.swift` (module `iosApp`, Swift 5 mode):
  `import shared` is the framework above, `FirebaseCore` and `FirebaseMessaging` come from the
  Firebase Swift package.
- `:compose-resources` — the `compose-resources` directory of the app bundle, where the iOS Compose
  resources runtime reads every module's resources from
  (`compose-resources/composeResources/<package>/…` of `Res` and `UiRes`), assembled by
  `compose_resources_bundle` from `//app/shared:shared_resources` and
  `//app/ui-components:ui_components_resources`. The target is named `compose-resources` because the
  tree artifact, as a structured resource, lands at the root of the bundle under its own name.
- `//app/iosApp:KotlinConf` — the `ios_application` (`com.kotlinconf.iosapp`, iPhone and iPad, iOS
  16.0 and later): `iosApp/Info.plist`, the entitlements, the asset catalog (the launch image), the
  Firebase `GoogleService-Info.plist`, `PrivacyInfo.xcprivacy`, the app icon (the Icon Composer
  bundle `iosApp/AppIcon.icon`, from which `actool` also renders the sizes for iOS before 26; it is
  the only icon source, as rules_apple rejects an `.icon` bundle together with an `.appiconset`) and
  the version (below). It links with `-ObjC` and `-lsqlite3`, which the Firebase static libraries
  need (Bazel compiles Objective-C without modules, so their autolink hints are absent), and
  `-dead_strip` (`-Wl,-dead_strip`), which drops unused cinterop wrappers from the Kotlin/Native
  static caches (such as KMPNotifier's CocoaPods `FirebaseMessagingVersionNumber` globals, absent
  from SwiftPM's `FirebaseMessaging`).
- Firebase: `Package.swift` and `Package.resolved` in `app/iosApp` declare the
  `firebase-ios-sdk` package (11.15.0, the pins the old Xcode project resolved), and the
  `swift_deps` extension of rules_swift_package_manager in `MODULE.bazel` builds `FirebaseCore` and
  `FirebaseMessaging` from source (a one-time compile of about two minutes). Its repository rules run
  `swift package describe`, which needs Xcode; the `app/iosApp` package is deleted on Linux, so
  nothing requests those repositories there. To change the version, edit `Package.swift` and refresh
  `Package.resolved` with `bazel run @swift_package//:resolve`.
- `:ipa_test` — a macOS-only `sh_test` (`check_ios_app.sh`) of the IPA: bundle id, version,
  `CFBundlePackageType`, display name, background modes, icon name, an arm64 simulator Mach-O with
  the Objective-C classes of the Kotlin code (`SharedMain_iosKt`, `SharedIOSNotificationsKt`) and of
  Firebase (`FIRApp`, `FIRMessaging`), and the resources the app reads at runtime (the Compose
  resource trees of both modules, `aboutlibraries.json`, a font, `Assets.car`,
  `GoogleService-Info.plist`, `PrivacyInfo.xcprivacy`).
- `:xcodeproj` (`tags = ["manual"]`) — the Xcode project of the Bazel targets, from
  rules_xcodeproj, for working on the Swift sources.

The Kotlin/Native target needs no flag: rules_apple builds the dependencies of `ios_application` for
the platform of `--ios_multi_cpus` (`sim_arm64`, set in `.bazelrc`, or `arm64` for a device), whose
constraints the Kotlin/Native toolchains of rules_kotlin match, so the framework is linked for
`ios_simulator_arm64` or `ios_arm64` accordingly.

```shell
bazel build //app/iosApp:KotlinConf          # KotlinConf.ipa for the arm64 simulator
bazel test //app/iosApp:ipa_test             # the checks of the IPA above
bazel run //app/iosApp:KotlinConf            # install and launch in the booted simulator
BAZEL_APPLE_DEVICE_UDID=<udid> BAZEL_SIMCTL_LAUNCH_FLAGS="" bazel run //app/iosApp:KotlinConf
                                             # a chosen simulator, launched without attaching the console
bazel run //app/iosApp:xcodeproj             # generates app/iosApp/KotlinConf.xcodeproj (ignored by git)
bazel build --ios_multi_cpus=arm64 -c opt //app/iosApp:KotlinConf   # a device build, see below
bazel cquery --output=files //app/iosApp:KotlinConf                 # where the IPA is
```

The IPA is written to the output directory of the iOS configuration
(`bazel-out/ios_sim_arm64-fastbuild-…-ST-<hash>/bin/app/iosApp/KotlinConf.ipa`), so `bazel-bin/`
does not point to it: ask `cquery`. A cold build takes about five minutes on an M-series Mac, on top
of the downloads (the Kotlin/Native distribution with the LLVM toolchain, the Firebase sources): the
Firebase compile and the link of the debug framework (about four minutes); a warm one takes a few
seconds. `bazel run` boots nothing by itself: start a simulator first (or let rules_apple choose
one; it opens the Simulator app). The app launches with the privacy notice of the first launch, with
the Kodee illustration, strings and fonts from the Bazel-packaged resources, and Firebase Messaging
initialised.

A device build signs with the provisioning profile "KotlinConf iOS App for notifications" of team
`2ZEFAR8TH3` (`local_provisioning_profile` in `BUILD.bazel`, selected only for
`--ios_multi_cpus=arm64`): the profile and the signing certificate must be installed on the
machine (`~/Library/MobileDevice/Provisioning Profiles`), which is a one-time setup in Xcode. The
simulator build needs none, which is what CI builds. Not verified here: a device build (no profile on
the development machine), a `-c opt` link of the framework, and an App Store archive/upload (Bazel
builds the IPA; uploading it is a manual step, e.g. with Transporter or `xcrun altool`).

Working in Xcode: `bazel run //app/iosApp:xcodeproj` generates the project, which builds through
Bazel in its own output base (so the first Xcode build is a cold one), and `xcodebuild -project
app/iosApp/KotlinConf.xcodeproj -scheme KotlinConf -destination 'generic/platform=iOS Simulator'
build` succeeds on it. The generated project is not committed (`*.xcodeproj/` is in `.gitignore`);
Xcode's Archive action is not supported by it, use the Bazel build above for releases.

## Versioning

The version of the apps is declared once, in `version.bzl` (`VERSION_NAME`, `VERSION_CODE`):

- `//app/androidApp` takes it as `versionName` and `versionCode` in the `manifest_values` of the APK;
- `//app/iosApp:KotlinConf` puts it in the `Info.plist` as `CFBundleShortVersionString` and `CFBundleVersion`
  through `apple_bundle_version` (the checked-in `Info.plist` has no version keys);
- `//app/shared` generates the `app_version` string resource of the About screen,
  `"<name> (<code>)"`, into `values/version.xml` (`write_file :version_xml`), so there is no
  committed `version.xml`.

To release, edit `version.bzl` and rebuild; there is no `prepareRelease`-style script.

## Backend deployment

`bazel build //backend:backend_deploy.jar` produces the runnable jar of the Ktor server
(`backend` is a rules_java `java_binary` over the `kt_jvm_library`, main class
`io.ktor.server.netty.EngineMain`). `Procfile` is `web: java -jar backend_deploy.jar -port=$PORT`,
so a platform that runs a Procfile (Heroku) starts the jar that is deployed to it; the deployment
itself is to upload the jar built by Bazel (for example `heroku deploy:jar`, or the `backend`
artifact of the CI workflow), as a Gradle/buildpack build of the repository is not possible any
more. Smoke test (verified): `java -jar backend_deploy.jar -port=8089`, then
`curl -f localhost:8089/healthz` answers 200, `/config` the JSON of the current year, and `/admin/`
404 (the jar has no `admin/` resources, see [Unsupported](#unsupported) for the optional deploy-time
bundle). The settings come from the environment (`DB0_*`, `ADMIN_SECRET`, `CONFERENCE_BASE_URL`). A
live Heroku deploy and a container image are not covered.

## Unsupported

What the Gradle build had and the Bazel build deliberately does not have:

- **The web app** (`app/webApp`, the `wasmJs` and `js` targets and the `webMain`, `jsMain`,
  `wasmJsMain` source sets) and its GitHub Pages deployment: rules_kotlin has no JS/Wasm platform.
  The sources are in the Git history before the migration, at `ac7b40cc` (the last Gradle revision).
- **The admin panel UI** (`app/adminApp`, a Kotlin/JS Compose HTML single-page app the Gradle build
  bundled into the resources of the backend under `admin/`), for the same reason; its sources are at
  `ac7b40cc` too. This is the one functional difference between the Bazel-built backend and the
  Gradle-built one: the server still mounts `/admin` on the `admin/` classpath resources
  (`AdminPanelRoutes.kt`, a `staticResources` with `index.html` as index and fallback), but the
  deploy jar has no such resources, so `/admin`, `/admin/` and every path below answer 404 with an
  empty body (verified on `backend_deploy.jar`; the server starts and the other routes are not
  affected). The JSON API the panel reads, `/{year}/vote/all` and `/{year}/feedback/summary` (admin
  secret; `AdminVoteInfo`/`AdminFeedbackInfo` of `AdminDtos.kt`) and the public
  `/{year}/conference`, is built and tested (`AdminVotesApiTest`).

  Optionally, at deploy time only, the panel can be built out of tree from `ac7b40cc` and handed
  to the server as classpath resources, without a Gradle build or a generated file in this
  repository:

  ```sh
  git worktree add ../kotlinconf-gradle ac7b40cc                 # the last Gradle revision, out of tree
  (cd ../kotlinconf-gradle && ./gradlew :app:adminApp:jsBrowserDistribution)   # downloads Node.js and Yarn itself
  mkdir -p deploy/admin
  cp ../kotlinconf-gradle/app/adminApp/build/dist/js/productionExecutable/{index.html,admin.js} deploy/admin/
  java -cp backend_deploy.jar:deploy io.ktor.server.netty.EngineMain -port=8080
  ```

  With `admin/index.html` and `admin/admin.js` on the classpath, `/admin/` serves the page,
  `/admin/admin.js` the bundle and any other `/admin/...` path the page again, as the SPA expects
  (verified with placeholder files). Copying the two files into `backend/src/main/resources/admin/`
  before `bazel build //backend:backend_deploy.jar` packs them into the jar too (the resource glob
  of `//backend` takes them), but they are build outputs: do not commit them. The bundle carries its
  own copies of the wire models (`AdminVoteRow` and `AdminFeedbackRow`, mirrors of `AdminDtos.kt`,
  and `Conference` of `core`, read with `ignoreUnknownKeys`), so it fits a backend whose
  `AdminDtos.kt` and `core` models still match `ac7b40cc`; a rename or removal there makes a bundle
  of that revision stale, and the panel's sources would have to be carried along to rebuild it.
- The ProGuard configuration of the desktop release distributable (`compose-desktop.pro`): the
  desktop app is a plain `kt_jvm_binary`, unshrunk.
- The Jib container image, Compose Hot Reload, the `nativeDistributions` (DMG/MSI/DEB) of the
  desktop app, and the Power Assert plugin (assertion messages only).
- The Android release build type (R8 with `proguard-rules.pro`, the release signing key): the APK is
  the debug variant. The `proguard-rules.pro` template was deleted; add `proguard_specs` to a
  release `android_binary` together with a signing step when needed.
- A signed iOS device build in CI and the App Store upload (see [`app/iosApp`](#appiosapp)).
- `app/shared/src/commonMain/composeResources/files/aboutlibraries.json` is the committed export of
  the AboutLibraries plugin and stays a plain resource: Bazel has no generator for it, so refresh it
  by hand (run the AboutLibraries export on the dependency list of `app/shared`, e.g. from a
  checkout of the Git history that has the Gradle build, and commit the result) whenever the
  dependencies change.
- The IDE project model is the Bazel plugin's (`.bazelproject`), not Gradle's.
