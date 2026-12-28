# Third-party notices

FocusCoin itself is MIT-licensed (see `LICENSE`). It includes or links the third-party material below.

## 1. Built-in adult-site list

`app/adult-list/adult_domains.txt.gz` (stored gzip-compressed; the build unpacks it into the app's assets as `adult_domains.txt`) is derived from one of the alternate hosts files published by the StevenBlack/hosts project: the alternate that contains only that project's adult-content extension, with no base list.

- Project: https://github.com/StevenBlack/hosts
- Licence: MIT, https://github.com/StevenBlack/hosts/blob/master/license.txt

Changes made: the domains were extracted from the hosts file, normalised to the app's domain format, de-duplicated and sorted. How the file was built is in `docs/ADULT_LIST.md` and `tools/build-adult-list.py`.

That extension merges the lists below. Authors, sources and licences are as recorded in the StevenBlack/hosts project for each source, read on 29 December 2026. The changes described above apply to all of them.

| Author | Source | Licence |
|---|---|---|
| BigDargon | https://github.com/bigdargon/hostsVN | MIT, Copyright (c) 2026 BigDargon |
| Clefspeare13 | the author's project is no longer on GitHub | MIT |
| Sinfonietta | https://github.com/Sinfonietta/hostfiles (two lists) | MIT, Copyright (c) 2016 Sinfonietta |
| brijrajparmar27 | https://github.com/brijrajparmar27/host-sources | CC BY 4.0, https://creativecommons.org/licenses/by/4.0/ |
| Tiuxo | https://github.com/tiuxo/hosts | CC BY 4.0, https://creativecommons.org/licenses/by/4.0/ |

The MIT-licensed lists carry the same permission notice as the text below, each under its own copyright line given in the table.

The StevenBlack/hosts licence text:

```
The MIT License (MIT)

Copyright © 2026 Steven Black

Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the “Software”), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies
of the Software, and to permit persons to whom the Software is furnished to do
so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED “AS IS”, WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS
FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
```

## 2. Libraries shipped in the app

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

## 3. Test-only tools

JUnit, kotlinx-coroutines-test, Robolectric, AndroidX Test, Compose UI Test and Roborazzi are used only by the unit tests and are not shipped in the app.
