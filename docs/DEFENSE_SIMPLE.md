# Защита простыми словами

## 0. Главное

В проекте около 6700 строк, но **на защите не нужно знать всё**. Все темы курса показываются
на 10 простых файлах из папки `src/signalmaze/model` (по 20-60 строк). Остальное (облако, live-файл,
потоки, отрисовка) называется **бонусом** и объясняется одной фразой.

Если спросят про сложную часть, ответь одной фразой из раздела 3 и переведи разговор на простой
пример: «Главная идея там та же, что вот здесь...» и открой файл из таблицы ниже.

## 1. Что знать наизусть (10 файлов)

| Файл | Строк | Какие темы показывает |
|---|---|---|
| `model/SpecialCell.java` | 20 | абстрактный класс, абстрактные методы |
| `model/Resistor.java`, `Capacitor.java`, `Via.java` | 20 | наследование, `@Override`, полиморфизм |
| `model/SpecialCellFactory.java` | 20 | паттерн Factory, `switch` по enum |
| `model/DifficultyStrategy.java` | 50 | интерфейс, паттерн Strategy |
| `model/AbstractDifficulty.java` + `EasyDifficulty.java` | 40 + 35 | абстрактный класс реализует интерфейс, `super(...)`, `protected` |
| `model/Settings.java` | 55 | инкапсуляция: `private` поля, геттеры, сеттер с проверкой |
| `model/ScoreEntry.java` | 65 | record, `Comparable`, `Comparator`, исключения при разборе |
| `model/Leaderboard.java` | 70 | `ArrayList`, сортировка, Stream, `TreeMap` |
| `exceptions/*.java` | по 15 | свои исключения, иерархия |
| `model/GameModel.java`, только метод `enterCell()` | 10 | полиморфный вызов `special.onEnter(this)` |

Перед защитой прочитай каждый файл из таблицы вслух и объясни себе каждую строку.

## 2. Темы курса: где показать и что сказать

### 1) Введение в ООП и Java
- **Где:** `Main.java` (точка входа `main`), структура пакетов `model`, `view`, `controller`.
- **Сказать:** «ООП держится на четырёх принципах: инкапсуляция, наследование, полиморфизм, абстракция. Программа разделена по MVC: `model` хранит логику игры и ничего не знает о Swing, `view` рисует, `controller` связывает их и обрабатывает ввод».
- **Вопрос:** что такое JVM, JDK, JRE? **Ответ:** JDK = компилятор `javac` + JRE; JRE = JVM + библиотеки; JVM выполняет байткод `.class`, поэтому Java работает на любой ОС.

### 2) Классы и объекты
- **Где:** `Resistor` (класс), `new Resistor()` в `SpecialCellFactory` (объект).
- **Сказать:** «Класс это чертёж, объект это экземпляр в памяти. У класса есть поля (состояние) и методы (поведение). `static` принадлежит классу, а не объекту: например, `Resistor.SPEED_MULTIPLIER` общая для всех резисторов».
- **Вопрос:** чем `record` отличается от класса? **Ответ:** `ScoreEntry` это record: компилятор сам делает `private final` поля, конструктор, геттеры, `equals`, `hashCode`, `toString`. Удобно для неизменяемых данных.

### 3) Конструкторы и инкапсуляция
- **Где:** `Settings.setPlayerName` (проверка в сеттере), `AbstractDifficulty(String name)` (конструктор), `EasyDifficulty()` вызывает `super("Easy")`.
- **Сказать:** «Поля `private`, доступ только через методы. Сеттер `setPlayerName` не пустит неправильное имя: вызывает `PlayerName.validate` и бросает `InvalidPlayerNameException`. Значит объект всегда в корректном состоянии. `Leaderboard.getEntries()` отдаёт `unmodifiableList`, поэтому снаружи список нельзя испортить».
- **Вопрос:** что будет, если не написать конструктор? **Ответ:** компилятор добавит пустой конструктор по умолчанию, но только если других конструкторов нет.

### 4) Отношения между классами
- **Композиция** (часть не живёт без целого): `GameModel` создаёт и владеет двумя `BoardLayer`, внутри каждого `Maze`.
- **Агрегация** (целое хранит части, созданные снаружи): `Leaderboard` хранит список `ScoreEntry`.
- **Ассоциация / зависимость** (использует): `AppController` использует `FileManager`; `Resistor.onEnter(GameModel model)` получает модель параметром.
- **Наследование** (is-a): `Resistor` является `SpecialCell`.
- **Сказать:** «has-a это композиция и агрегация, is-a это наследование. Я везде, где можно, предпочитаю композицию».

### 5) Наследование
- **Где:** `Resistor extends SpecialCell`, `EasyDifficulty extends AbstractDifficulty`, `CorruptedDataException extends SignalMazeException extends Exception`.
- **Сказать:** «Подкласс получает поля и методы родителя и добавляет своё. `super(...)` вызывает конструктор родителя: `EasyDifficulty` передаёт имя "Easy" в `AbstractDifficulty`, и общий код (`getName`, `toString`, `clamp`) написан один раз».
- **Вопрос:** множественное наследование? **Ответ:** классов нельзя (только один `extends`), интерфейсов можно сколько угодно.

### 6) Полиморфизм и переопределение
- **Где:** `GameModel.enterCell()`: `special.onEnter(this);`
- **Сказать:** «Переменная типа `SpecialCell`, а реальный объект может быть `Resistor`, `Capacitor` или `Via`. Java во время выполнения вызывает нужную версию `onEnter`. Поэтому в модели нет ни одного `if (type == RESISTOR)`. Это переопределение (`@Override`), полиморфизм времени выполнения».
- **Перегрузка (overloading)**, не путать с переопределением: одно имя, разные параметры, выбирается при компиляции. Пример: два метода `runInBackground(...)` в `AppController` (с 3 и с 4 параметрами).
- **Вопрос:** зачем `@Override`? **Ответ:** компилятор проверит, что метод действительно переопределяет родительский; опечатка в имени станет ошибкой компиляции.

### 7) Абстракция и абстрактные классы
- **Где:** `SpecialCell` (abstract, два абстрактных метода), `AbstractDifficulty`.
- **Сказать:** «Нельзя создать `new SpecialCell()`: это общее понятие "особая клетка". Абстрактный класс может иметь и готовый код, и поля, и конструктор (как `AbstractDifficulty`), а абстрактные методы обязан реализовать подкласс».
- **Вопрос:** абстрактный класс или интерфейс? **Ответ:** интерфейс это контракт «что умеет» без состояния; абстрактный класс это общая основа с полями и кодом. Поэтому `DifficultyStrategy` интерфейс, а `AbstractDifficulty` хранит общее поле `name`.

### 8) Интерфейсы
- **Где:** `DifficultyStrategy` (свой интерфейс со `static` методами), `GameListener` (все методы `default`), `Comparable<ScoreEntry>` у `ScoreEntry`, `Serializable`.
- **Сказать:** «`GameModel` работает с любой сложностью через интерфейс, не зная конкретный класс. Новая сложность это новый класс, игру менять не надо (принцип открытости/закрытости). `default`-методы в `GameListener` позволяют слушателю переопределить только нужные события».
- **Вопрос:** функциональный интерфейс? **Ответ:** интерфейс с одним абстрактным методом, его можно задать лямбдой: `SimpleDocumentListener`, `Comparator`, `Runnable`.

### 9) Обработка исключений
- **Где:** `exceptions/` (своя иерархия), `ScoreEntry.fromCsv` (бросает `CorruptedDataException`, ловит `NumberFormatException` и `DateTimeParseException`), `FileManager` (try-with-resources).
- **Сказать:** «Checked исключения (`IOException`, мои `SignalMazeException`) компилятор заставляет обработать или объявить в `throws`. Unchecked (`RuntimeException`, например `NumberFormatException`) не заставляет. Я ловлю низкоуровневую ошибку и бросаю свою с понятным текстом, передавая исходную как cause. В GUI ошибка показывается через `JOptionPane`, программа не падает».
- **try-with-resources:** `try (BufferedReader reader = ...)` сам закрывает файл даже при ошибке; работает с любым `AutoCloseable`.
- **Вопрос:** зачем `finally`? **Ответ:** выполняется всегда; пример `AppController.showDialogueOnce`: `model.resume()` в `finally`, чтобы игра не осталась на паузе при ошибке.

### 10) Collections Framework
| Коллекция | Где | Почему именно она |
|---|---|---|
| `ArrayList` | `Leaderboard.entries` | порядок и доступ по индексу (место в рейтинге) |
| `HashMap` | `BoardLayer`: клетка -> особая клетка | поиск по ключу за O(1) |
| `HashSet` | `MazeGenerator` посещённые клетки | быстрый `contains`, без дублей |
| `ArrayDeque` | `MazeGenerator` как стек, `GameController.heldDirections` | быстрые добавление и удаление с концов |
| `TreeMap` | `Leaderboard.bestLevelByPlayer` | ключи отсортированы по алфавиту |
| `LinkedHashMap` | `LeaderboardPanel.SORT_OPTIONS` | запоминает порядок добавления |
- **Сказать:** «`List` упорядочен и допускает дубли, `Set` без дублей, `Map` пары ключ-значение. Чтобы `HashSet`/`HashMap` работали с моими объектами, нужны `equals` и `hashCode`; у record они генерируются сами, поэтому `Cell` можно класть в `HashSet`».
- **Сортировка:** `Collections.sort(entries)` использует `ScoreEntry.compareTo`; другие порядки задают `Comparator` `BY_NAME`, `BY_DATE`.

### Остальные темы списка (кратко)
- **Generics:** `LoadResult<T>` (свой generic record), `runInBackground(..., Callable<T>, Consumer<T>)`. «Тип проверяется при компиляции, не нужны приведения типов».
- **File I/O:** `FileManager`: настройки в `.properties`, рекорды в CSV через `BufferedReader/BufferedWriter`, сохранение игры через сериализацию `ObjectOutputStream`.
- **SOLID:** S: `FileManager` только файлы, `GameModel` только логика. O: новая сложность = новый класс. L: любой `SpecialCell` можно подставить вместо родителя. I: `GameListener` с `default`-методами. D: `AppController` зависит от интерфейса `RemoteLeaderboard`, а не от Firebase.

## 3. Сложные части: одна фраза на каждую

| Если спросят про | Ответ |
|---|---|
| `SwingWorker`, `runInBackground` | «Чтение файлов идёт в фоновом потоке, чтобы окно не зависало; результат возвращается в поток Swing». |
| `javax.swing.Timer` в `GameController` | «Игровой цикл: каждые 16 мс обновляю модель и перерисовываю, примерно 60 кадров в секунду». |
| `LeaderboardWatcher` | «Фоновый поток следит за файлом рекордов; если файл изменился, таблица обновляется сама». |
| `FileLock` | «Блокировка файла, чтобы два окна игры не записали рекорды одновременно». |
| пакет `cloud`, Firebase | «Бонус: общий онлайн-лидерборд. Через HTTP отправляю рекорд в бесплатную базу Firebase и получаю чужие рекорды. Контроллер знает только интерфейс `RemoteLeaderboard`». |
| `MiniJson` | «Маленький разборщик JSON, чтобы не подключать библиотеку». |
| `BoardRenderer` | «Рисование через `Graphics2D` в `paintComponent`: линии, круги, свечение». |
| `MazeGenerator` | «Обход в глубину со стеком: идём в случайного непосещённого соседа, ломаем стену; тупик, значит шаг назад. Получается лабиринт, где из любой клетки есть ровно один путь». |
| Почему так много кода | «Основная часть простая, это пакет `model`. Остальное бонусы: автосохранение, импорт/экспорт, онлайн-таблица, тесты». |

**Честно можно сказать:** «Часть сложного кода я писал с помощью документации и ИИ, но разобрал, как он работает».
Это лучше, чем путаться. Только скажи это, если спросят прямо.

## 4. Лайв-кодинг: 5 типовых задач (все проверены, компилируются)

Общий порядок: 1) вслух скажи, что меняешь и почему; 2) найди место через поиск по проекту (Ctrl+Shift+F);
3) запусти `run.bat` и покажи результат.

### Задача 1. «Добавь новую сложность» (наследование, интерфейс, Strategy)
Новый файл `model/InsaneDifficulty.java`:
```java
package signalmaze.model;

public class InsaneDifficulty extends AbstractDifficulty {
    public InsaneDifficulty() {
        super("Insane");
    }

    @Override public int columnsFor(int level) { return MAX_COLS; }
    @Override public int rowsFor(int level) { return MAX_ROWS; }
    @Override public double heatDrainFor(int level) { return 6.0 + 0.5 * (level - 1); }
    @Override public int specialsPerTypeFor(int level) { return 2; }
    @Override public double levelCompleteBonus() { return 20.0; }
}
```
В `DifficultyStrategy.all()` добавить `new InsaneDifficulty()` в `List.of(...)`.
Сложность сама появится в Settings. Сказать: «Игру я не менял, только добавил класс: принцип открытости/закрытости».

### Задача 2. «Добавь новую клетку» (абстрактный класс, полиморфизм, Factory)
1. `SpecialType`: добавить `COOLANT` после `VIA,`.
2. Новый класс `model/Coolant.java`:
```java
package signalmaze.model;

public class Coolant extends SpecialCell {
    @Override
    public SpecialType getType() {
        return SpecialType.COOLANT;
    }

    @Override
    public void onEnter(GameModel model) {
        model.addHeat(25);
    }
}
```
3. `GameModel`: новый метод рядом с `switchLayer()`:
```java
void addHeat(double amount) {
    heat = Math.min(heat + amount, HEAT_MAX);
    fire(l -> l.heatChanged(getHeatRatio()));
}
```
4. `SpecialCellFactory`: `case COOLANT -> new Coolant();`
5. `Theme.specialColor`: `case COOLANT -> java.awt.Color.CYAN;` (без этого не скомпилируется: switch-выражение должно покрыть все значения enum).
6. `BoardRenderer.drawSpecial`: `case COOLANT -> fillCircle(g, p, s * 0.2, Theme.specialColor(type));`
7. `GameModel.placeSpecials`: после строки с `CAPACITOR` добавить
   `placeRandom(layer, SpecialType.COOLANT, 1, cols, rows, usedOnLayer);`

Сказать: «`enterCell` я не трогал: он вызывает `onEnter`, и полиморфизм сам выберет `Coolant`».

### Задача 3. «Добавь сортировку по сложности» (Comparator, коллекции)
В `ScoreEntry` рядом с `BY_DATE`:
```java
public static final Comparator<ScoreEntry> BY_DIFFICULTY =
        Comparator.comparing(ScoreEntry::difficulty).thenComparing(Comparator.naturalOrder());
```
В `LeaderboardPanel`, в блоке `static { ... }`: `SORT_OPTIONS.put("Difficulty", ScoreEntry.BY_DIFFICULTY);`

### Задача 4. «Посчитай рекорды по сложностям» (HashMap)
В `Leaderboard` (и `import java.util.HashMap;`):
```java
public Map<String, Integer> countByDifficulty() {
    Map<String, Integer> counts = new HashMap<>();
    for (ScoreEntry e : entries) {
        counts.put(e.difficulty(), counts.getOrDefault(e.difficulty(), 0) + 1);
    }
    return counts;
}
```

### Задача 5. «Добавь своё исключение» (exceptions, инкапсуляция)
Например: громкость в настройках только 0..100.
```java
// exceptions/InvalidVolumeException.java
package signalmaze.exceptions;

public class InvalidVolumeException extends SignalMazeException {
    public InvalidVolumeException(String message) {
        super(message);
    }
}
```
В `Settings`:
```java
private int volume = 50;

public int getVolume() {
    return volume;
}

public void setVolume(int volume) throws InvalidVolumeException {
    if (volume < 0 || volume > 100) {
        throw new InvalidVolumeException("Volume must be 0..100, got " + volume);
    }
    this.volume = volume;
}
```
Сказать: «Checked исключение: вызывающий код обязан его обработать, поэтому неправильное значение не попадёт в объект».

## 5. План подготовки на один вечер (~3.5 часа)

| Время | Что делать |
|---|---|
| 0:00-0:15 | Запусти `run.bat`, сыграй один уровень, открой Settings и Leaderboard. Запусти `test.bat`. |
| 0:15-1:15 | Раздел 2: темы 5-8 (наследование, полиморфизм, абстракция, интерфейсы). Открой файл из таблицы и скажи ответ **вслух**. Это самые частые вопросы. |
| 1:15-1:45 | Темы 9-10 (исключения, коллекции): `ScoreEntry.fromCsv`, `Leaderboard`, таблица коллекций. |
| 1:45-2:00 | Темы 1-4 бегло, они самые лёгкие. |
| 2:00-2:15 | Перерыв. |
| 2:15-3:00 | Лайв-кодинг на копии папки проекта: **задача 1** (сложность) и **задача 3** (сортировка) руками, потом запусти игру. Если остаётся время, задача 2 (клетка). |
| 3:00-3:20 | Раздел 3: прочитай фразы для сложных частей 2 раза. |
| 3:20-3:30 | Прогони демо: New Game, Esc, Ctrl+S, проиграть, ввести имя, Leaderboard. |

Если времени совсем мало, минимум: темы 5-8 вслух + задача 1 руками + раздел 3.
Утром перед защитой: 10 минут на таблицу из раздела 1 и фразы из раздела 3.
