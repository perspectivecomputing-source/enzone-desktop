# Additions

Dated log of features and intentional changes made in **this fork**.  
Newest entries at the top. One date block per work session when possible.

## How to append

```markdown
## YYYY-MM-DD

- **Feature / change name** — short description; key files or modules touched.
```

---

## 2026-11-22

- **Rebrand to Enzone** — display name, README, fastlane, discoverium, docs, and drawable assets renamed from CloudStream to Enzone.
- **Custom application ID** — `applicationId` set to `com.krish.enzone`. Namespace kept as `com.lagradost.cloudstream3` for extension compatibility. (`app/build.gradle.kts`)
- **Official Enzone logo** — transparent logo at `branding/enzone-logo-transparent.png`; launcher icons replaced across densities.
- **Local SDK config** — added `local.properties` with `sdk.dir` for Windows Android SDK (gitignored).
- **AGent docs** — added/updated `architecture.md`, `Additions.md`, and apps docs under `AGent/`.
