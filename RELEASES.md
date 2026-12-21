# Release Management

This document explains how to create and manage releases on GitHub.

## Current Release: v0.1.0

**Date**: 21 Dec 2026  
**Tag**: `v0.1.0` (already created and pushed to GitHub)  
**APK**: `app/build/outputs/apk/debug/app-debug.apk` (84.46 MB)

## How to Create a GitHub Release

### Manual Method (via GitHub Web UI)

1. **Go to Releases**:
   - https://github.com/GuyInAThong/Stock-APP-LLM/releases

2. **Create Release**:
   - Click "Create a new release"
   - **Tag version**: `v0.1.0` (already pushed, should appear in dropdown)
   - **Release title**: "v0.1.0 - OCR Expiry Auto-Fill"
   - **Description**:
     ```
     ## Features
     - OCR-based expiry date and freshness extraction from package text
     - Auto-fill scanner dialog with recognized dates
     - Auto-set item.freshDays if OCR found freshness period
     - Database schema 7 with indexes
     
     ## Build Info
     - Compile: ✓ (138 unit tests pass)
     - APK: 84.46 MB
     - Min SDK: 23, Target: 37
     - Languages: EN + pt-PT
     
     ## Known Limitations
     - No camera frame capture (future enhancement)
     - Date formats: DD/MM/YYYY, YYYY-MM-DD, DD-MM-YYYY, DD.MM.YYYY
     - No text month names yet (e.g., "31 Dec 2026")
     
     ## Device Test Required
     - Install APK and test OCR with real packages
     - Run migrations 1→7 on real database
     - Validate Cook UI
     ```

3. **Attach APK**:
   - Scroll to "Attach binaries" section
   - Drag & drop or select: `C:\Users\Vitaliy\LLM\LLM-Code\app\build\outputs\apk\debug\app-debug.apk`
   - GitHub will upload and display the file size

4. **Publish**:
   - Click "Publish release"
   - GitHub will create the release and make APK downloadable

### Alternative: Using GitHub CLI

If you have GitHub CLI installed:

```bash
cd C:\Users\Vitaliy\LLM\LLM-Code

# Create release with APK
gh release create v0.1.0 \
  --title "v0.1.0 - OCR Expiry Auto-Fill" \
  --notes "OCR feature complete. See CHANGELOG in handoff.md for details." \
  app/build/outputs/apk/debug/app-debug.apk

# Or if tag already exists (which it does):
gh release create v0.1.0 \
  --title "v0.1.0 - OCR Expiry Auto-Fill" \
  app/build/outputs/apk/debug/app-debug.apk
```

## Future Releases

### Version Naming
Use semantic versioning: `v{MAJOR}.{MINOR}.{PATCH}`
- `v0.1.0` - First public release (OCR + base features)
- `v0.2.0` - Next feature (Camera frame capture, OCR refinements)
- `v1.0.0` - Production ready (after device testing, hardening)

### Release Checklist

Before creating a release:
- [ ] All changes committed: `git status` shows clean working tree
- [ ] Latest changes pushed: `git push origin master`
- [ ] Tests pass: `.\\gradlew testDebugUnitTest`
- [ ] APK built: `.\\gradlew assembleDebug`
- [ ] APK location: `app/build/outputs/apk/debug/app-debug.apk`
- [ ] Git tag created: `git tag -a v{VERSION} -m "Release message"`
- [ ] Tag pushed: `git push origin v{VERSION}`
- [ ] Update handoff.md Change Log
- [ ] Commit handoff.md update: `git commit -m "Release v{VERSION}"`
- [ ] Push: `git push origin master`

### Example: Release v0.2.0

```bash
# After final commit on master
git tag -a v0.2.0 -m "Release v0.2.0: Camera frame capture + OCR refinements"
git push origin v0.2.0

# Update handoff.md with Change Log entry
# Commit and push
git add handoff.md
git commit -m "Release v0.2.0"
git push origin master

# Then create release on GitHub (manual or CLI)
# Upload APK to release
```

## Downloading Releases

Users (or you) can download APKs from:
- **Releases page**: https://github.com/GuyInAThong/Stock-APP-LLM/releases
- **Latest release**: https://github.com/GuyInAThong/Stock-APP-LLM/releases/latest

## Important Notes

- **APK in repo**: NEVER commit `app-debug.apk` to the repository. `.gitignore` enforces this.
- **Build artifacts**: All `.apk`, `.aab` files are ignored by git. Only release on GitHub.
- **Release notes**: Always include comprehensive release notes (features, known issues, build info).
- **Versioning**: Follow semantic versioning for consistency.

## CI/CD (Optional Future Enhancement)

You can automate APK building and releasing with GitHub Actions. Example workflow:

```yaml
# .github/workflows/release.yml
name: Build Release APK

on:
  push:
    tags:
      - 'v*'

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v2
      - uses: actions/setup-java@v2
        with:
          java-version: '11'
      - run: ./gradlew assembleDebug
      - uses: softprops/action-gh-release@v1
        with:
          files: app/build/outputs/apk/debug/app-debug.apk
        env:
          GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}
```

This would automatically:
1. Detect when you push a tag like `v0.2.0`
2. Build the APK
3. Create a GitHub release
4. Upload APK automatically

For now, do it manually until GitHub Actions is set up.
