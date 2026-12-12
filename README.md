# DonutHomes

Homes plugin with a GUI. Click a bed to teleport, set or delete homes from the menu.

- `/home` (or `/homes`) opens the GUI, `/home <n>` teleports straight there
- `/sethome [n]`, `/delhome <n>`
- teleport countdown with titles, cancels if you move
- `homes.limit.<n>` gives a player n homes, ops get all of them
- `homes.bypass` skips the countdown
- imports homes from the old Skript version (`homes::<uuid>::<n>`)

Data is saved to `plugins/DonutHomes/homes.yml`.

## Building

Needs Java 25. Made for Paper 26.3.

```
./gradlew build
```
