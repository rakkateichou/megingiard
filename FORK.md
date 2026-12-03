# Megingiard r

A personal fork of [Megingiard](https://github.com/stormpanda/megingiard) for an AYN Thor. Its release build installs
as `com.stormpanda.megingiard`, signed with the fork's own key, so official releases can't update it. In the launcher
it's called "Megingiard r" and its icon has an orange "r" badge. Its in-app update check and "Add to Obtainium"
button point at this fork.

## What it changes

The fork's commits on branch `megingiard-r`, on top of upstream `main` (`git log upstream/main..megingiard-r`):

- A Russian ЙЦУКЕН layout for the virtual keyboard, a globe button that switches RU/EN, and Android's keyboard layout
  for the virtual keyboard kept in step with it (so apps receive real Cyrillic).
- Numpad keys in the MacroPad keyboard picker.
- Fixes: PC games whose binary shares a name with a Wine built-in are detected; screen capture runs while anchor
  tools sample frames.
- Its own name, icon badge, update source and release workflow.

## Releases

`.github/workflows/megingiard-r.yml` runs every 6 hours, on every push to `megingiard-r` and on demand (Actions >
Megingiard r > Run workflow). When upstream `main` or `megingiard-r` has changed since the last release, it rebases
the fork's commits onto upstream inside the run (the branch itself is not rewritten), builds the release APK, checks
it is signed with the fork's key, and publishes it as a release named after its version, e.g.
`0.12.0-SNAPSHOT-r.3`. Obtainium on the device follows these releases.

- Set the repository variable `UPSTREAM_CHANNEL` to `release` to follow upstream's releases instead of `main`.
- If the fork's commits no longer rebase cleanly, the run fails (GitHub emails about failed runs) and they need
  rebasing by hand.
- Pull requests to `megingiard-r` get a build check without a release.

Secrets: `KEYSTORE` (the keystore, base64), `KEYSTORE_KEY_ALIAS`, `KEYSTORE_KEY_PASSWORD`, `KEYSTORE_STORE_PASSWORD`.
The keystore is also kept off GitHub; without it no update can be installed over the app.
