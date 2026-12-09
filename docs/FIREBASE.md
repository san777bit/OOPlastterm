# Облачный лидерборд: настройка Firebase (5 минут, один раз)

Ничего скачивать не нужно. Игра общается с Firebase через встроенный в Java `HttpClient`.
Настраивает один человек (владелец проекта), остальные просто получают проект с заполненным
`data/cloud.properties`.

## 1. Создать проект

1. Открой https://console.firebase.google.com и войди своим Google-аккаунтом.
2. **Create a project** (Создать проект) → имя, например `signalmaze`. Google Analytics можно выключить.
3. Тариф остаётся бесплатный (Spark), карта не нужна.

## 2. Создать базу

1. Слева **Build → Realtime Database** → **Create Database**.
2. Регион любой (ближе всего обычно `europe-west1`).
3. Режим: **Start in locked mode** (правила зададим сами на следующем шаге).

## 3. Вставить правила

1. Вкладка **Rules**.
2. Удали всё и вставь содержимое файла [`docs/firebase-rules.json`](firebase-rules.json).
3. **Publish**.

Что делают правила:
- читать рекорды может кто угодно (это публичная таблица);
- писать можно только **новую** запись: старые нельзя изменить или удалить;
- запись проверяется: имя 1..16 символов, уровень 1..999, сложность Easy/Normal/Hard, дата `ГГГГ-ММ-ДД`, лишних полей нет.

## 4. Подключить игру

1. На вкладке **Data** вверху есть адрес базы, вида
   `https://signalmaze-xxxxx-default-rtdb.firebaseio.com` или
   `https://signalmaze-xxxxx-default-rtdb.europe-west1.firebasedatabase.app`.
2. В игре: **Scores → Cloud Leaderboard (Firebase)...** → вставь адрес → OK.
   Игра проверит соединение и напишет, сколько рекордов в облаке.
   Адрес сохранится в `data/cloud.properties` (можно вписать и вручную: `firebaseUrl=...`).
3. Передай проект друзьям вместе с этим файлом: у всех будет один общий лидерборд.

## Как это работает

| Действие | HTTP-запрос |
|---|---|
| прочитать все рекорды | `GET <адрес>/signalmaze/scores.json` |
| добавить рекорд | `POST <адрес>/signalmaze/scores.json?print=silent` с JSON `{"name":..,"level":..,"difficulty":..,"date":..}` |
| live-обновления | тот же GET с заголовком `Accept: text/event-stream`: соединение остаётся открытым, Firebase сам присылает события `put`/`patch` |

- Нет интернета: игра работает как раньше, рекорд ложится в `data/cloud-outbox.csv` и отправляется при следующем запуске или следующем рекорде.
- Связь оборвалась: поток переподключается сам, паузы растут 1, 2, 4 ... 30 секунд.
- На экране рекордов зелёная строка показывает состояние: `CLOUD live`, `connecting...`, `offline, retrying...`.

## Если что-то не так

| Сообщение | Причина |
|---|---|
| Access denied by the database rules | правила не вставлены или не опубликованы (HTTP 401) |
| Database not found | опечатка в адресе (HTTP 404) |
| No connection to the server | нет интернета или неверный домен |
| The database address must start with https:// | вставлен не тот адрес |

Выключить облако: **Scores → Cloud Leaderboard** → очистить поле → OK.
