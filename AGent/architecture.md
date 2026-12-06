# Architecture

High-level map of this Enzone fork. Update when modules, packaging, or UI architecture change.

## Overview

Enzone is an **extension-based media player** forked from [recloudstream/cloudstream](https://github.com/recloudstream/cloudstream). The core app ships with no video sources; providers are loaded as plugins/extensions.

| | |
|---|---|
| **Display name** | Enzone |
| **Application ID** | `com.krish.enzone` |
| **Code namespace** | `com.lagradost.cloudstream3` (unchanged — keeps CloudStream extensions compatible) |

## Modules

```
Enzone (root)
├── app/          Android application
├── library/      Extension API surface
├── shared/       Shared KMP / Compose code
├── desktopApp/   Desktop Compose experiment
├── docs/         Dokka / docs module
└── branding/     Enzone logo assets
```

Android app sources: `app/src/main/java/com/lagradost/cloudstream3/`.

**Application class:** `CloudStreamApp` — context, prefs keys, shared app state (class name kept for compatibility).
