# Шпаргалка к защите: Signal Maze

## 1. О чём игра (30 секунд)

Ты сигнал на двухслойной печатной плате. Надо дойти от площадки в левом верхнем углу до чипа в правом нижнем, пока плата не перегрелась (полоса COOLING падает со временем). Резистор замедляет, конденсатор ускоряет, via (жёлтое кольцо) переносит на другой слой с другой разводкой. Каждый пройденный уровень даёт охлаждение, следующая плата больше, перегрев быстрее. Лабиринт генерируется алгоритмом recursive backtracker.

Архитектура MVC: `model` ничего не знает о Swing, `view` только рисует, `controller` связывает их и обрабатывает ошибки.

## 2. Где каждое требование в коде

| Требование | Где показать |
|---|---|
| JFrame + layout managers | `MainFrame` (CardLayout), `GamePanel` и `LeaderboardPanel` (BorderLayout), `HudPanel` (FlowLayout), `MainMenuPanel` и `SettingsDialog` (GridBagLayout + GridLayout) |
| 3+ компонента кроме кнопок и меток | JTable (`LeaderboardPanel`), JComboBox, JTextField, JCheckBox (`SettingsDialog`), JProgressBar (`HudPanel`), JMenuBar (`MainFrame`), JTextArea (`DialogueDialog`), JDialog, JOptionPane, JFileChooser |
| Listeners | ActionListener (кнопки, меню), WindowListener (`MainFrame`: закрытие окна), DocumentListener (поиск в таблице), Key Bindings (`GameController.installKeyBindings`) |
| 2+ экрана или диалога | 3 экрана в CardLayout (меню, игра, рекорды) + `SettingsDialog`, `DialogueDialog` |
| GUI не зависает | `AppController.runInBackground` через SwingWorker; `Main` создаёт GUI через `SwingUtilities.invokeLater` |
| Игровой цикл + paintComponent | `GameController`: `javax.swing.Timer` 16 мс; `BoardPanel.paintComponent`, `BoardRenderer` |
| 3+ коллекции с generics | см. раздел 4 |
| Сортировка или поиск | `ScoreEntry implements Comparable`, компараторы `BY_NAME` и `BY_DATE`; `Leaderboard.query` (Stream filter + sorted); `Leaderboard.bestLevelByPlayer` (Collectors.toMap в TreeMap) |
| 2+ паттерна с комментарием `// Pattern:` | см. раздел 3 |
| try/catch, try-with-resources | весь `FileManager`; `AppController.saveSettings`, `askPlayerName`, `showDialogueOnce` |
| Свои исключения (3 шт.) | пакет `exceptions`: `CorruptedDataException`, `InvalidPlayerNameException`, `DialogueLoadException`, общий родитель `SignalMazeException` |
| Сообщения в GUI | JOptionPane в `AppController.showError` / `showWarning` / `showFileError`; статусная строка `GamePanel.showStatus`; красный текст ошибки в `SettingsDialog` |
| Чтение и запись файлов | `FileManager`: Properties через `java.nio.file`, CSV через BufferedReader/BufferedWriter и PrintWriter, Scanner для диалогов, сериализация через ObjectOutputStream/ObjectInputStream |
| JFileChooser | `AppController.saveGame`, `loadGame`, `exportScores`, `importScores` |
| Нет абсолютных путей | `FileManager`: `Paths.get("data")`, всё относительно папки проекта |
| Бонусы | автосохранение при выходе + кнопка Continue, резервная копия `leaderboard.csv.bak`, импорт и экспорт CSV, лог-файл, облачный live-лидерборд на Firebase (пакет `cloud`), 80 тестов (`SelfTest` + `CloudSelfTest`), фильтр десериализации |

## 3. Паттерны: что, где, зачем

**MVC (общая архитектура).** Model: `GameModel` и пакет model. View: пакет view. Controller: `AppController`, `GameController`. Зачем: логику игры можно тестировать без окна (так работает `SelfTest`), а GUI можно менять, не трогая правила.

**Observer.** `GameListener` (наблюдатель) и `GameModel.addListener` / `fire` (субъект). Подписчики: `HudPanel`, `BoardPanel`, `GameController`. Зачем: модель не знает о Swing и не вызывает `hud.setLevel()` напрямую. Если добавить, например, звук, это будет новый слушатель без изменений в модели. В Swing тот же паттерн: `addActionListener`.

**Strategy.** `DifficultyStrategy` и `Easy`/`Normal`/`HardDifficulty`. `GameModel.startLevel` спрашивает у стратегии размер платы, скорость перегрева и количество спец-клеток. Зачем: новая сложность — это новый класс, `GameModel` не меняется (принцип Open/Closed). Выбирается в JComboBox настроек. Компараторы `ScoreEntry.BY_*` тоже стратегии сортировки.

**Factory.** `SpecialCellFactory.create(SpecialType)`. Генератор уровня знает только тип, а не конкретный класс. Зачем: создание объектов в одном месте; новая клетка — новый класс плюс одна строка в switch.

**Singleton.** `FileManager.getInstance()`: приватный конструктор, статическое поле, `synchronized`. Зачем: один владелец папки `data` и её структуры, чтобы два объекта не писали один и тот же файл. Это не «глобальная переменная ради удобства», а единственный менеджер ресурса, как и советует методичка.

## 4. Коллекции: что и почему

| Коллекция | Где | Почему именно она |
|---|---|---|
| `ArrayList<ScoreEntry>` | `Leaderboard.entries` | порядок важен (это рейтинг), доступ по индексу, сортировка `Collections.sort` |
| `HashMap<Cell, SpecialCell>` | `BoardLayer.specials` | при каждом шаге нужно знать, что лежит в клетке: O(1) по ключу. В ArrayList был бы перебор O(n) |
| `HashSet<Cell>` | `MazeGenerator` (visited), `GameModel.placeSpecials` (занятые клетки) | только вопрос «есть или нет», O(1), без дубликатов |
| `HashSet<String>` | `Progress.seenDialogues` | уникальные id показанных диалогов |
| `ArrayDeque<Cell>` как стек | `MazeGenerator.generate` | push/pop с одного конца за O(1); итеративный backtracker без рекурсии, поэтому нет StackOverflowError |
| `ArrayDeque<Direction>` как дек | `GameController.heldDirections` | новая нажатая клавиша в начало (`addFirst`); при отпускании возвращаемся к предыдущей |
| `LinkedHashMap<String, Comparator>` | `LeaderboardPanel.SORT_OPTIONS` | сохраняет порядок вставки, поэтому пункты в JComboBox идут в нужном порядке |
| `TreeMap<String, Integer>` | `Leaderboard.bestLevelByPlayer` | ключи (имена) автоматически отсортированы |
| `List.copyOf`, `unmodifiableMap` | `GameModel.fire`, `BoardLayer.getSpecials` | защитные копии и неизменяемые представления (инкапсуляция) |

`Cell` — это record, поэтому `equals` и `hashCode` сгенерированы автоматически. Без них HashMap и HashSet работали бы неправильно: два объекта с одинаковыми координатами считались бы разными ключами.

## 5. Исключения: как устроено

- Иерархия: `Exception` → `SignalMazeException` → 3 своих класса. Все checked: вызывающий обязан их обработать, компилятор это проверяет.
- `FileManager` не показывает окон, он только бросает конкретные исключения. Решение, что сказать пользователю, принимает `AppController` (разделение ответственности).
- В `loadGame` низкоуровневые ошибки переводятся в понятные: `StreamCorruptedException | EOFException` → «файл повреждён», `InvalidClassException` → «другая версия игры». Причина сохраняется через `cause`.
- `runInBackground`: исключение из фонового потока приходит обёрнутым в `ExecutionException`. Достаём `getCause()` и по типу выбираем сообщение (`NoSuchFileException`, `AccessDeniedException`, `CorruptedDataException`, `IOException`).
- Проверка до ошибки: `PlayerName.validate` (пусто, длиннее 16 символов, запятая ломает CSV), `GameModel.validate` для загруженного сохранения (уровень, heat, координаты в пределах платы).
- Пустых catch нет. Везде есть лог или сообщение. Последний рубеж: `Thread.setDefaultUncaughtExceptionHandler` в `Main`.
- `PrintWriter` не бросает исключений, поэтому в `exportLeaderboard` есть проверка `checkError()`. Хороший вопрос на защите.

## 6. Файлы

- Первый запуск: `Files.exists` → нет файла → значения по умолчанию, без сообщений.
- Битый файл: читаем то, что можно; остальное попадает в предупреждения `LoadResult<T>` (generic record) и показывается одним окном.
- Безопасная запись рекордов: копия `.bak`, запись во временный файл, затем `Files.move(ATOMIC_MOVE)`. Если программа упадёт посередине, старый файл не испортится.
- Безопасная десериализация: `ObjectInputFilter` пропускает только классы `signalmaze.**` и JDK (защита от вредоносных файлов).

## 6.1. Live-лидерборд без сервера

Сервер не нужен: «сервером» служит общий файл.

- `LeaderboardWatcher` (пакет util) — фоновый daemon-поток. `WatchService` получает от ОС событие об изменении папки, плюс раз в 2 секунды сравнивается `Files.getLastModifiedTime` (облачные и сетевые папки не всегда шлют события).
- Колбэк приходит из фонового потока, поэтому в `AppController.startLeaderboardWatcher` стоит `SwingUtilities.invokeLater`: Swing трогаем только из EDT.
- `reloadLeaderboardLive`: файл читается в SwingWorker, новые записи находятся через `HashSet` (contains за O(1)), появляется сообщение «New score: ...».
- `FileManager.saveLeaderboard`: `synchronized` (потоки этой программы) + `FileLock` (другие окна игры). Читаем файл, объединяем через `LinkedHashSet` (без дублей), пишем через temp-файл. Поэтому два игрока не затирают рекорды друг друга.
- Меню *Scores > Shared Leaderboard Folder...*: JFileChooser в режиме `DIRECTORIES_ONLY`. Путь сохраняется в settings (абсолютный путь выбран пользователем через JFileChooser, это разрешено методичкой).
- Ограничения (честно сказать на защите): облачная синхронизация идёт с задержкой, а FileLock не работает между разными компьютерами через облако. Для настоящего онлайна нужен сервер или база данных.

Демо: запусти игру **дважды**, открой в первом окне Leaderboard, проиграй во втором. Через ~1 секунду в первом окне появится новый рекорд и жёлтая надпись.

## 6.2. Облачный лидерборд (Firebase, без скачивания)

- Пакет `cloud`. Интерфейс `RemoteLeaderboard` и реализация `FirebaseLeaderboard`. Контроллер знает только интерфейс: это **D из SOLID** (зависимость от абстракции) и Strategy. В тесте вместо Firebase подставляется `FakeRemote`.
- Только JDK: `java.net.http.HttpClient`. `GET .../signalmaze/scores.json` читает всё, `POST` добавляет запись (Firebase сам даёт уникальный ключ).
- **Live**: тот же GET с заголовком `Accept: text/event-stream` (Server-Sent Events). Соединение не закрывается, Firebase присылает строки `event: put` и `data: {"path":..., "data":...}`. `LiveScoreCache` хранит `HashMap<ключ, ScoreEntry>` и применяет события.
- `MiniJson`: свой маленький JSON-парсер (рекурсивный спуск, `LinkedHashMap`/`ArrayList`), чтобы не подключать библиотеку. Битый JSON даёт `CorruptedDataException`.
- Проверка данных из облака: `FirebaseLeaderboard.fromJson` прогоняет запись через `ScoreEntry.fromCsv`, то есть те же правила, что для CSV (повторное использование кода).
- Исключения: `CloudSyncException` (сервер ответил ошибкой, хранит HTTP-код), сетевые ошибки остаются `IOException` (`ConnectException`, `HttpTimeoutException`); `showFileError` переводит их в понятный текст.
- Офлайн: `CloudScoreService` кладёт рекорд в `data/cloud-outbox.csv` и шлёт из одного фонового потока (`Executors.newSingleThreadExecutor`). Не ушло, значит осталось в файле до следующего раза. Удаление при обходе через `Iterator.remove()`.
- Потоки: live-поток daemon, переподключение с экспоненциальной паузой 1..30 с; колбэки идут в Swing через `SwingUtilities.invokeLater`.
- Безопасность: правила базы (`docs/firebase-rules.json`) разрешают только **новые** записи и проверяют поля. Честно: ключа нет, поэтому подделать рекорд в пределах правил технически можно; для учебного проекта это нормально, в продакшене нужна авторизация.

Демо: две копии игры (или два компьютера) с одним `data/cloud.properties`. Проиграть в одной, во второй рекорд появится почти сразу. Выключить Wi-Fi, проиграть: статус «will be sent later», включить, перезапустить: рекорд ушёл.

## 7. Сценарий демо (5 минут)

1. Запустить `run.bat` или конфигурацию SignalMaze в IDE. Открыть Settings, ввести имя `a,b` → сообщение об ошибке. Ввести нормальное имя, выбрать сложность.
2. New Game → диалог-вступление. Пройти уровень: показать резистор, конденсатор, via (смена слоя и подсказка).
3. Esc → пауза. Ctrl+S → JFileChooser → сохранить.
4. Закрыть окно крестиком → автосохранение. Запустить снова → Continue → игра на том же месте. Это доказывает persistence.
5. Ctrl+O → `data/saves/sample_hard_level10.sms` (готовый пример). Затем Ctrl+O → `samples/corrupted_save.sms` → понятная ошибка, без падения.
6. Проиграть (дождаться перегрева) → ввести пустое имя → ошибка → ввести нормальное → место в рейтинге.
7. Leaderboard: поиск по имени, сортировка. Import CSV → `samples/broken_scores.csv` → 2 строки импортированы, 4 пропущены с объяснением. Export CSV.
8. Удалить `data/leaderboard.csv` или испортить `data/settings.properties` → перезапуск → игра стартует, предупреждение.
9. Scores → Cloud Leaderboard: показать общий онлайн-лидерборд (если Firebase настроен, см. `docs/FIREBASE.md`).
10. При желании запустить `test.bat` → 80 тестов.

## 8. Вопросы по темам курса (с примерами из проекта)

**Введение в ООП и Java.** Четыре принципа: инкапсуляция, наследование, полиморфизм, абстракция. JDK = компилятор + JRE; JRE = JVM + библиотеки; `javac` создаёт байткод (.class), JVM его исполняет, поэтому программа переносима.

**Классы и объекты.** `Maze` — класс, `new Maze(8, 6)` — объект. `static`: `MazeGenerator.generate` и `DifficultyStrategy.all()` принадлежат классу, а не объекту. `Cell` — record, то есть неизменяемый класс данных.

**Конструкторы и инкапсуляция.** Цепочка конструкторов: `GameModel()` вызывает `this(new Random())`. Конструктор проверяет данные: `Maze` бросает `IllegalArgumentException` при размере меньше 1. Поля private; `Settings.setPlayerName` не даст записать неверное имя. `Maze.removeWall` package-private, поэтому стены может менять только генератор. `getSpecials()` возвращает неизменяемое представление.

**Связи между классами.** Композиция: `GameModel` владеет двумя `BoardLayer`, `BoardLayer` владеет `Maze` (живут и умирают вместе). Агрегация: `GameModel` хранит список `GameListener`, которые существуют сами по себе. Ассоциация: `GameController` → `GameModel`. Зависимость: `SpecialCellFactory` создаёт `SpecialCell`. Реализация: `HudPanel implements GameListener`.

**Наследование.** `Resistor extends SpecialCell`; `NeonButton extends JButton` (переопределён только `paintComponent`, всё поведение кнопки унаследовано); `EasyDifficulty extends AbstractDifficulty`; исключения `extends SignalMazeException`. `super(...)` есть в конструкторах исключений и `NeonButton`. Множественного наследования классов в Java нет из-за проблемы ромба; несколько интерфейсов реализовать можно.

**Полиморфизм и переопределение.** `special.onEnter(this)` в `GameModel.enterCell`: какой код выполнится, решается во время выполнения (динамическое связывание), без if/switch по типу. Overriding: `paintComponent`, `toString` в `AbstractDifficulty`, `compareTo`. Overloading: два `runInBackground` с разным числом параметров, два конструктора `NeonButton`.

**Абстракция и абстрактные классы.** `SpecialCell` (abstract, методы без тела) и `AbstractDifficulty` (общий код: имя, `toString`, `clamp`). Абстрактный класс может иметь поля и конструктор, интерфейс задаёт контракт без состояния. Объект абстрактного класса создать нельзя.

**Интерфейсы.** `GameListener` (default-методы: слушатель переопределяет только нужное), `DifficultyStrategy` (static-методы `all`, `byName`), `AppActions` (view вызывает контроллер, не зная его класса). Функциональный интерфейс: `SimpleDocumentListener` превращает 3 метода в один, поэтому можно писать лямбду. Лямбды и ссылки на методы: `fire(l -> l.gameOver(level))`, `ScoreEntry::playerName`.

**Исключения.** Checked (`IOException`, свои) нужно обработать или объявить в `throws`. Unchecked (`IllegalArgumentException`, `IndexOutOfBoundsException`) — ошибки программиста. `finally` выполняется всегда (`runInBackground`, `showDialogueOnce`). Try-with-resources сам вызывает `close()` (интерфейс AutoCloseable). Multi-catch: `catch (StreamCorruptedException | EOFException e)`. Порядок catch: от частного к общему.

**Collections Framework.** Интерфейсы `List`, `Set`, `Map`, `Deque` и их реализации. ArrayList и LinkedList: доступ по индексу O(1) против O(n), но вставка в середину у LinkedList дешевле. HashMap и TreeMap: O(1) без порядка против O(log n) с сортировкой. Для HashSet и HashMap нужны корректные `equals` и `hashCode`.

**Generics.** Типобезопасность на этапе компиляции и никаких приведений типов: `List<ScoreEntry>`, `Map<Cell, SpecialCell>`. Свой generic-тип: `LoadResult<T>`. Generic-метод: `<T> void runInBackground(String, Callable<T>, Consumer<T>)`. Wildcard: `Comparator<? super T>` внутри `thenComparing`. Type erasure: в рантайме `List<String>` и `List<Integer>` — один класс.

**File I/O.** Байтовые потоки (`ObjectOutputStream`, `BufferedOutputStream`) и символьные (`BufferedReader`, `PrintWriter`). Буферизация уменьшает число обращений к диску. Сериализация: `implements Serializable`, `serialVersionUID` для совместимости версий. NIO: `Path`, `Files.exists`, `Files.newBufferedReader`, `Files.move`.

**SOLID.**
- S: `FileManager` только файлы, `BoardRenderer` только рисование, `GameModel` только правила.
- O: новая сложность или новая спец-клетка добавляются новым классом.
- L: любую `DifficultyStrategy` или `SpecialCell` можно подставить вместо другой, и игра работает.
- I: `GameListener` с default-методами, поэтому никто не обязан реализовывать ненужное.
- D: `GameModel` зависит от интерфейса `DifficultyStrategy`, а views зависят от `AppActions`, а не от конкретного контроллера.

Рефакторинг по сравнению с Godot-версией: магические числа стали константами и стратегиями; логика отделена от отрисовки; общий код меню и игры вынесен в `BoardRenderer`.

## 9. Вероятные «каверзные» вопросы

- **Почему Key Bindings, а не KeyListener?** KeyListener работает только у компонента с фокусом; после клика по меню фокус теряется. `WHEN_IN_FOCUSED_WINDOW` работает всегда.
- **Почему `javax.swing.Timer`, а не `Thread.sleep` в цикле?** Timer срабатывает в EDT, поэтому модель и GUI живут в одном потоке и синхронизация не нужна. `sleep` в EDT заморозил бы окно.
- **Зачем `invokeLater` в `GameController.layerChanged`?** Чтобы модальный диалог не открылся посреди `tick()`: сначала модель заканчивает шаг, потом показывается подсказка.
- **Почему dt ограничен 0.1 с?** Если окно подвисло, огромный dt мгновенно «сжёг» бы весь heat.
- **Почему поле `HashMap`, а не `Map`, в `BoardLayer`?** Поле сериализуемого класса должно быть Serializable, а интерфейс `Map` таким не является.
- **Чем `Comparable` отличается от `Comparator`?** Comparable — естественный порядок внутри класса (`ScoreEntry.compareTo`), Comparator — внешние альтернативные порядки (`BY_NAME`, `BY_DATE`).
- **Как гарантируется, что лабиринт проходим?** Recursive backtracker строит остовное дерево: каждая клетка достижима, между любыми двумя ровно один путь. Это проверяет тест `mazeIsPerfect`.
- **Что будет при сохранении на уровне, который уже пройден?** `canSave()` разрешает сохранять только в PLAYING и PAUSED, а `validate` отклоняет файл, где игрок стоит на чипе.

- **Почему не Firebase SDK?** Требование «ничего не скачивать»; REST-API Firebase хватает обычного `HttpClient`. Заодно видно работу с HTTP, JSON и потоками.
- **Что если интернет пропал во время игры?** Игра не замечает: рекорд сохраняется локально и в outbox, live-поток сам переподключается.

## 10. Перед защитой

- [ ] Проект открыт в IDE и запускается конфигурацией SignalMaze (рабочая папка — корень проекта).
- [ ] `test.bat` показывает 80 passed.
- [ ] Firebase настроен по `docs/FIREBASE.md`, адрес в `data/cloud.properties`, интернет на защите есть (иначе показать офлайн-режим).
- [ ] В `data/saves` лежат примеры, в `samples/` битые файлы.
- [ ] Открыт `docs/UML.md` (или схема на бумаге).
- [ ] Можешь за 1 минуту найти в коде каждый паттерн (поиск по `// Pattern:`).
- [ ] Попробуй сам небольшие правки: новая сложность `InsaneDifficulty`, новая спец-клетка, изменение `EFFECT_TIME`. Такое часто просят сделать на защите.
