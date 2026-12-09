# Signal Maze: UML class diagrams

Mermaid diagrams. They render on GitHub, in IntelliJ (Markdown preview with Mermaid
enabled) and in VS Code (with the "Markdown Preview Mermaid Support" extension),
or you can paste them into https://mermaid.live.

## 1. Architecture (MVC)

```mermaid
classDiagram
    direction LR
    class Main
    class AppController {
        -FileManager files
        -GameModel model
        -Settings settings
        -Progress progress
        -Leaderboard leaderboard
        +newGame()
        +saveGame()
        +loadGame()
        +quit()
    }
    class GameController {
        -Deque~Direction~ heldDirections
        -Timer loop
        +startNewRun(DifficultyStrategy)
        +startFromSnapshot(GameSnapshot)
    }
    class AppActions {
        <<interface>>
    }
    class MainFrame
    class GamePanel
    class HudPanel
    class BoardPanel
    class MainMenuPanel
    class LeaderboardPanel
    class GameModel
    class FileManager {
        <<Singleton>>
    }

    Main ..> AppController : creates
    AppController ..|> AppActions
    AppController --> MainFrame
    AppController --> GameController
    AppController --> GameModel
    AppController --> FileManager
    GameController --> GameModel
    GameController --> GamePanel
    MainFrame *-- MainMenuPanel
    MainFrame *-- GamePanel
    MainFrame *-- LeaderboardPanel
    GamePanel *-- HudPanel
    GamePanel *-- BoardPanel
    MainMenuPanel ..> AppActions : calls
    LeaderboardPanel ..> AppActions : calls
    BoardPanel ..> GameModel : reads
```

## 2. Observer pattern

```mermaid
classDiagram
    class GameListener {
        <<interface>>
        +levelStarted(int)
        +heatChanged(double)
        +layerChanged(int, boolean)
        +effectChanged(String, SpecialType)
        +levelCompleted(int, double)
        +gameOver(int)
        +stateChanged(GameState)
    }
    class GameModel {
        -List~GameListener~ listeners
        +addListener(GameListener)
        +removeListener(GameListener)
        -fire(Consumer~GameListener~)
    }
    GameModel o-- "*" GameListener : notifies
    HudPanel ..|> GameListener
    BoardPanel ..|> GameListener
    GameController ..|> GameListener
```

## 3. Strategy pattern (difficulty)

```mermaid
classDiagram
    class DifficultyStrategy {
        <<interface>>
        +getName() String
        +columnsFor(int) int
        +rowsFor(int) int
        +heatDrainFor(int) double
        +specialsPerTypeFor(int) int
        +levelCompleteBonus() double
        +all()$ List~DifficultyStrategy~
        +byName(String)$ DifficultyStrategy
    }
    class AbstractDifficulty {
        <<abstract>>
        -String name
        #clamp(int,int,int)$ int
    }
    DifficultyStrategy <|.. AbstractDifficulty
    AbstractDifficulty <|-- EasyDifficulty
    AbstractDifficulty <|-- NormalDifficulty
    AbstractDifficulty <|-- HardDifficulty
    GameModel --> DifficultyStrategy : uses
```

## 4. Factory pattern and polymorphic special cells

```mermaid
classDiagram
    class SpecialCell {
        <<abstract>>
        +getType()* SpecialType
        +onEnter(GameModel)*
    }
    class SpecialCellFactory {
        +create(SpecialType)$ SpecialCell
    }
    class SpecialType {
        <<enumeration>>
        RESISTOR
        CAPACITOR
        VIA
    }
    SpecialCell <|-- Resistor
    SpecialCell <|-- Capacitor
    SpecialCell <|-- Via
    SpecialCellFactory ..> SpecialCell : creates
    SpecialCellFactory ..> SpecialType
    BoardLayer o-- "*" SpecialCell : HashMap~Cell, SpecialCell~
    BoardLayer *-- Maze
    GameModel *-- "2" BoardLayer
```

## 5. Singleton and file I/O

```mermaid
classDiagram
    class FileManager {
        <<Singleton>>
        -FileManager instance$
        -FileManager(Path)
        +getInstance()$ FileManager
        +loadSettings() LoadResult~Settings~
        +loadProgress() LoadResult~Progress~
        +loadLeaderboard() LoadResult~Leaderboard~
        +saveLeaderboard(List~ScoreEntry~)
        +exportLeaderboard(List~ScoreEntry~, Path)
        +importLeaderboard(Path) LoadResult~Leaderboard~
        +loadDialogue(String) Dialogue
        +saveGame(GameSnapshot, Path)
        +loadGame(Path) GameSnapshot
    }
    class LoadResult~T~ {
        <<record>>
        +T data
        +List~String~ warnings
    }
    FileManager ..> LoadResult
    FileManager ..> GameSnapshot
```

## 6. Exceptions

```mermaid
classDiagram
    Exception <|-- SignalMazeException
    SignalMazeException <|-- CorruptedDataException
    SignalMazeException <|-- InvalidPlayerNameException
    SignalMazeException <|-- DialogueLoadException
    SignalMazeException <|-- CloudSyncException
    class CloudSyncException {
        -int statusCode
    }
    class DialogueLoadException {
        -String dialogueId
    }
```

## 7. Cloud leaderboard (Dependency Inversion)

```mermaid
classDiagram
    class RemoteLeaderboard {
        <<interface>>
        +describe() String
        +fetchAll() List~ScoreEntry~
        +submit(ScoreEntry)
        +startLive(Consumer, Consumer)
        +close()
    }
    RemoteLeaderboard <|.. FirebaseLeaderboard
    AutoCloseable <|-- RemoteLeaderboard
    class FirebaseLeaderboard {
        -HttpClient http
        -String scoresUrl
        -liveLoop()
    }
    class LiveScoreCache {
        -HashMap~String,ScoreEntry~ scores
        +apply(String event, String json) boolean
    }
    class CloudScoreService {
        -ExecutorService sender
        -Path outbox
        +submit(ScoreEntry, Consumer)
        +retryOutbox(Consumer)
    }
    FirebaseLeaderboard ..> LiveScoreCache
    FirebaseLeaderboard ..> MiniJson
    CloudScoreService o-- RemoteLeaderboard
    CloudScoreService ..> FileManager
    AppController --> CloudScoreService
```
