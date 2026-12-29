# Third-party notices

FocusCoin itself is MIT-licensed (see `LICENSE`). It uses the third-party material below.

## 1. Libraries shipped in the app

From the `implementation` dependencies in `app/build.gradle.kts`. All are licensed under the Apache License 2.0 (https://www.apache.org/licenses/LICENSE-2.0).

| Library | Artifacts | Source |
|---|---|---|
| Jetpack Compose (via the Compose BOM) | `androidx.compose.ui:ui`, `ui-tooling-preview`, `androidx.compose.material3:material3`, `androidx.compose.material:material-icons-extended` | https://github.com/androidx/androidx |
| AndroidX Activity | `androidx.activity:activity-compose` | https://github.com/androidx/androidx |
| AndroidX Lifecycle | `lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-process`, `lifecycle-viewmodel-compose` | https://github.com/androidx/androidx |
| AndroidX Navigation | `androidx.navigation:navigation-compose` | https://github.com/androidx/androidx |
| AndroidX Room | `androidx.room:room-runtime`, `room-ktx` (`room-compiler` runs at build time only) | https://github.com/androidx/androidx |
| AndroidX DataStore | `androidx.datastore:datastore-preferences` | https://github.com/androidx/androidx |
| kotlinx.coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-android` | https://github.com/Kotlin/kotlinx.coroutines |
| Kotlin standard library | `org.jetbrains.kotlin:kotlin-stdlib` (added by the Kotlin plugin) | https://github.com/JetBrains/kotlin |

Debug builds also include `androidx.compose.ui:ui-tooling` and `androidx.compose.ui:ui-test-manifest` (Apache License 2.0, https://github.com/androidx/androidx). Release builds do not.

## 2. Test-only tools

JUnit, kotlinx-coroutines-test, Robolectric, AndroidX Test, Compose UI Test and Roborazzi are used only by the unit tests and are not shipped in the app.
