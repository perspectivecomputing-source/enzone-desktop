Source sets of the `:shared` Kotlin Multiplatform module
([project structure reference](https://kotlinlang.org/docs/multiplatform/compose-multiplatform-create-first-app.html#examine-the-project-structure)):

`commonMain` contains platform-independent Kotlin and Compose code shared by the Android app and the desktop app.

`androidMain` contains Android-specific implementations used by `:app`.

`jvmMain` contains desktop (Kotlin/JVM) implementations used by `:desktopApp`.
