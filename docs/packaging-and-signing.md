# Packaging, `jlink` & macOS Notarization

## 1. Compose Desktop `nativeDistributions` (`jlink` Modules)

`compose-window-chrome` uses JNA internally on Windows for Win32/DWM interop. When packaging a trimmed runtime image with Compose Desktop's `nativeDistributions` (`packageMsi`, `packageDmg`, `packageDeb`, `packageRpm`), include `jdk.unsupported` in your module list:

```kotlin
compose.desktop {
    application {
        nativeDistributions {
            modules(
                "jdk.unsupported",
                // ...plus any other modules your app uses
            )
        }
    }
}
```

(`java.desktop` is already included automatically by the Compose Desktop plugin.)

---

## 2. macOS Codesigning & Notarization Note

On macOS, `compose-window-chrome` does **not** load JNA at runtime (it uses OpenJDK's `apple.awt.*` properties directly). However, because `net.java.dev.jna:jna` is on the JVM classpath as a transitive dependency, its JAR embeds a native `libjnidispatch.jnilib` / Mach-O binary.

Apple's notarization service (`notarytool`) inspects Mach-O binaries inside application JARs under `Contents/app/` and requires every embedded native binary to be signed with your **Developer ID Application** certificate and hardened runtime (`--options runtime --timestamp`).

If your project does not already sign native libraries inside JARs, add a post-step after `createDistributable` / `createReleaseDistributable` on macOS that:
1. Scans `Contents/app/*.jar` for Mach-O entries (`.jnilib`, `.dylib`, or `.so` with Mach-O magic headers `0xFEEDFACF` / `0xCAFEBABE`, etc.).
2. Extracts each matching entry, signs it with:
   ```bash
   codesign --force --timestamp --options runtime --sign "Developer ID Application: <Your Identity>" <extracted-file>
   ```
3. Repacks the JAR (dropping any old `META-INF/*.SF|RSA|DSA|EC` signatures) and re-seals the `.app` bundle before packaging the `.dmg`.

> **Roadmap note:** A future JDK 22+/25+ Foreign Function & Memory (Panama FFM) backend is under consideration to remove JNA altogether for modern runtimes.

---

## 3. Local Co-Development with Another Gradle Project

### Composite Build (Instant Source Substitution)
To test local edits to `compose-window-chrome` inside a consuming app without publishing:

```bash
./gradlew :composeApp:run --include-build ../compose-window-chrome
```

Gradle automatically matches `hr.kotwave:compose-window-chrome` to the `:compose-window-chrome` module in this repository.

### `mavenLocal()` (Exact Published Artifact Verification)
To verify the compiled JAR, POM, sources JAR, and Dokka Javadoc JAR:

```bash
./gradlew :compose-window-chrome:publishToMavenLocal
```

Then add `mavenLocal()` temporarily in your consuming project's `settings.gradle.kts` to resolve `hr.kotwave:compose-window-chrome:0.1.0`.
