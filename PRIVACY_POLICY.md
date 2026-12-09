# Privacy Policy of KoriNote

KoriNote is an offline-first, open-source note-taking application derived from [YangDai2003/Kori](https://github.com/YangDai2003/Kori) and released under the **GNU AGPL-3.0** license.

## Data Collection

KoriNote does **not** collect, track, analyze, or sell any personal or confidential user information. No analytics SDKs, crash telemetry, or advertising libraries are included.

## Local Storage & Offline Editor

- All notes, folders, templates, settings, and inserted local images are stored privately on your device.
- The built-in rich-text editor (TipTap / ProseMirror) is bundled locally inside the app and runs completely offline without sending note contents to external servers.

## Permissions Requested

As declared in `AndroidManifest.xml`:

| Permission | Purpose |
|---|---|
| `android.permission.INTERNET` | Only used when you explicitly configure optional AI co-writer API endpoints or open external links / remote media inside notes. |
| `android.permission.ACCESS_NETWORK_STATE` | Checks network availability before optional online AI requests. |

## Data Sharing & Third-Party Services

KoriNote does not share any user data with third parties by default. If you manually enable the optional AI co-writer feature and provide your own API key/endpoint, prompts you explicitly send will be transmitted directly to the provider you configured.

## Data Deletion

All data resides locally on your device. You can delete individual notes or folders in the app, export backups at any time, or clear app storage / uninstall the app to remove all local data permanently.
