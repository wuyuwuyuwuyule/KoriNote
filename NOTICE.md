# Copyright & Third-Party Open Source Notices

## Project License

**KoriNote** is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**.
See [LICENSE.txt](LICENSE.txt) for the full license text.

---

## Upstream Attribution (AGPL-3.0 Section 5a Notice)

KoriNote is a derivative work based on **Kori**:

- **Upstream Project**: [YangDai2003/Kori](https://github.com/YangDai2003/Kori)
- **Original Author**: Yang Dai
- **License**: GNU Affero General Public License v3.0 (AGPL-3.0)
- **Modifications (2026)**:
  - Added an offline WYSIWYG rich-text editor (`rich-editor/`) powered by TipTap and ProseMirror, with zero Markdown syntax exposure, customizable pinned toolbar and ordering, 4-tier aspect-ratio-preserving image scaling, and Android WebView integration.
  - Added `NoteType.RICH_TEXT` as the default note format alongside existing plain text, Markdown, Todo.txt, and Drawing note types.
  - Redesigned the home screen with a horizontal folder filter bar, clean single-column rounded note cards, right-side local image thumbnails, and localized relative timestamps.
  - Rebranded as KoriNote with independent Android `applicationId` (`io.korinote.app`), custom adaptive launcher icons, and in-app attribution dialogs.

---

## Third-Party Open Source Libraries

### Rich-Text Editor (`rich-editor/`)
- **TipTap** (`@tiptap/core`, `@tiptap/pm`, `@tiptap/starter-kit`, and official extensions) — MIT License
  https://github.com/ueberdosis/tiptap
- **ProseMirror** — MIT License
  https://prosemirror.net/
- **esbuild** (build-time bundler) — MIT License
  https://esbuild.github.io/

### Android & Kotlin Libraries (`composeApp/`)
- **Jetpack Compose & Compose Multiplatform** — Apache License 2.0
- **Material 3 & Material Icons Extended** — Apache License 2.0
- **AndroidX (Activity, AppCompat, Biometric, Browser, DocumentFile, Glance, Room, DataStore, WebKit, PDF)** — Apache License 2.0
- **Kotlin & Kotlinx (Coroutines, Serialization, Datetime)** — Apache License 2.0
- **Koin** — Apache License 2.0
- **Coil** — Apache License 2.0
- **Koog Agents** — Apache License 2.0
