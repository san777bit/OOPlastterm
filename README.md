# Signal Maze

A Java Swing maze game. You are a signal on a two-layer circuit board: reach the
processor chip before the board overheats. Every level makes the board bigger
and makes it overheat faster.

![Game screen](docs/screenshots/game.png)

## Requirements

- JDK 17 or newer (developed with Temurin 21). No external libraries are used.

## How to run

- **Windows:** double-click `run.bat`, or run it from a terminal. It compiles into `out/` and starts the game.
- **IntelliJ IDEA:** open the folder and use the `SignalMaze` run configuration. The working directory must be the project root, because data files are read from `data/`.
- **VS Code:** open the folder (with the Java extension installed) and run the `SignalMaze` launch configuration.
- **Tests:** `test.bat` (or the `SelfTest` run configuration) runs 80 checks without JUnit.

## Controls

| Key | Action |
|---|---|
| WASD / arrows | move |
| Esc | pause menu |
| Ctrl+N / Ctrl+S / Ctrl+O | new / save / load game |
| Ctrl+L | leaderboard |
| F1 | how to play |

Red **resistors** slow you down, blue **capacitors** speed you up, and yellow **vias**
move you to the other board layer.

## Project structure

```
src/signalmaze/
  Main.java        entry point, starts Swing on the EDT
  model/           game logic, no Swing (GameModel, Maze, SpecialCell, ...)
  view/            Swing frames, panels, dialogs, custom drawing
  controller/      game loop, keyboard input, menus, file actions
  cloud/           online leaderboard: Firebase REST + live stream, JSON parser, outbox
  exceptions/      custom checked exceptions
  util/            FileManager (all file I/O), logging, LoadResult<T>
test/signalmaze/   SelfTest, SampleDataTool
data/              dialogues, leaderboard.csv, saves/ (sample saves)
samples/           broken files for the error-handling demo
docs/              UML diagram, screenshots, defense notes
```

## Data files

| File | Format | Written when |
|---|---|---|
| `data/settings.properties` | Properties | settings saved, on exit |
| `data/progress.properties` | Properties | new best level, dialogue seen |
| `data/leaderboard.csv` | CSV (+ `.bak` backup) | after each game over, on import |
| `data/saves/*.sms` | Java serialization | Save Game (JFileChooser) |
| `data/saves/autosave.sms` | Java serialization | on exit during a run, used by **Continue** |
| `data/dialogues/*.txt` | `SPEAKER\|text` lines | read only |
| `data/cloud.properties` | Properties | Firebase address, ships with the project |
| `data/cloud-outbox.csv` | CSV rows | scores waiting for the internet |
| `data/signalmaze.log` | text log | always |

## Live leaderboard (no server)

The leaderboard table updates by itself when the leaderboard file changes.
`LeaderboardWatcher` watches the file with `WatchService` and also checks its modification
time every 2 seconds, which covers cloud-synced and network folders.

- **Two windows on one PC:** start the game twice. A score saved in one window appears in the other.
- **Friends on different PCs:** *Scores > Shared Leaderboard Folder...* lets you choose a folder that
  everyone syncs (OneDrive, Google Drive, a network share). New scores arrive after the sync.
- Saving never overwrites other players' scores: under a `FileLock`, the file is read, merged with
  our scores and written back (`FileManager.saveLeaderboard`).
- Limitation: cloud sync is not instant (seconds to a minute), and file locks do not work across
  cloud-synced PCs, so two saves in the same second on different PCs can create a sync conflict copy.

## Cloud leaderboard (Firebase, nothing to install)

All players share one online leaderboard in a free Firebase Realtime Database. The game talks to it
with the JDK `HttpClient` only (no SDK, no libraries). Setup takes 5 minutes: [docs/FIREBASE.md](docs/FIREBASE.md).

- New scores are sent with `POST`; a streaming `GET` (`Accept: text/event-stream`) receives every
  change live, so all running games see a new score within a second.
- The address lives in `data/cloud.properties`, so every copy of the project uses the same board.
- Offline: scores wait in `data/cloud-outbox.csv` and are sent later; the stream reconnects with back-off.
- Security rules ([docs/firebase-rules.json](docs/firebase-rules.json)) allow only new, valid scores.

If any file is missing, the game starts with defaults. If a file is damaged, the game uses
defaults for the damaged part and tells the user what was wrong.

See [docs/UML.md](docs/UML.md) for the class diagram.
