## Summary

<!-- Briefly explain what this PR changes and why. Link any related issue (e.g. Closes #12). -->

## Platform Verification

Mark the environments verified for this change:

- [ ] Windows 10/11 (native snapping, Snap Layouts, edge resize, theme toggle)
- [ ] macOS (traffic-light alignment, fullscreen collapse)
- [ ] Linux (`Native` and/or `Custom` mode)
- [ ] N/A (docs / CI / non-platform change)

## Checklist

- [ ] Unit tests (and live `JFrame` tests where relevant) added or updated
- [ ] Ran `./gradlew :compose-window-chrome:check :compose-window-chrome:checkKotlinAbi :sample:compileKotlin`
- [ ] Public API changes documented with KDoc and ABI dump updated via `./gradlew :compose-window-chrome:updateKotlinAbi`
- [ ] `CHANGELOG.md` / `docs/` updated if user-facing behavior changed
