# Sobralis

Sobralis — приложение для поиска компании и организации совместных событий: прогулок, домашних встреч, вечеринок и поездок. Можно создать встречу, собрать заявки и подтвердить участников.

В репозитории есть клиент для Android и iOS на Kotlin и Compose Multiplatform, веб-клиент на React и TypeScript и backend на Kotlin, Spring Boot MVC, Hibernate/JPA, gRPC, Kafka и PostgreSQL. Корутины и R2DBC используются для фоновой доставки и обработки уведомлений.

Документация сверена с исходниками 10 декабря 2026 года. Реализованные сценарии и ограничения — в [BUSINESS_LOGIC.md](BUSINESS_LOGIC.md), следующие задачи — в [BACKEND_ROADMAP.md](BACKEND_ROADMAP.md).

## Запуск

Нужны Docker с Compose и интернет для первой сборки. Из корня репозитория:

```bash
cp -n .env.example .env
```

При первом запуске заполните `DB_PASSWORD` и `SERVICE_TOKEN` в `.env`. Для токена можно использовать `openssl rand -hex 32`. Не перезаписывайте уже настроенный `.env`; он исключён из Git и Docker build context.

```bash
docker compose up --build --remove-orphans -d
docker compose logs -f events-service
```

REST API: `http://localhost:8080/api/v1`. Готовность: `http://localhost:8080/actuator/health/readiness`. Веб-клиент использует REST, а Kafka и gRPC обслуживают связь между сервисами.

Остановка: `docker compose down`. Именованные volumes сохраняют данные. Для удаления данных не используйте `down -v`, если хотите их сохранить.

## Мобильный клиент

Мобильный проект находится в `mobile/` и собирается отдельно от backend. Сначала поднимите backend по инструкции выше и проверьте `http://localhost:8080/actuator/health/readiness`. Сценарии защиты и шаги для двух аккаунтов описаны в [USE_CASES.md](USE_CASES.md).

### Android

Нужны JDK 17 или 21, Android SDK Platform 34, Build Tools 34.0.0 и запущенный эмулятор. Android Studio открывает папку `mobile/` как Gradle-проект. Для установки из корня репозитория:

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew -p mobile installDebug
adb shell am start -n sobralis.mobile/.MainActivity
```

Эмулятор использует `http://10.0.2.2:8080`. Для Android-телефона с USB-отладкой выполните `adb reverse tcp:8080 tcp:8080` и добавьте `-PsobralisApiUrl=http://127.0.0.1:8080` к команде сборки и установки. Можно указать HTTPS-адрес развёрнутого backend тем же параметром.

### iOS

Нужны JDK 21, Xcode и установленный iOS Simulator Runtime. Откройте `mobile/iosApp/Sobralis.xcodeproj`, выберите схему `Sobralis` и симулятор iPhone, затем нажмите Run. Xcode собирает Kotlin-фреймворк из Gradle и добавляет ресурсы Compose.

Симулятор использует `http://localhost:8080`. Чтобы сменить адрес, задайте `SOBRALIS_API_URL` в Build Settings проекта или передайте его в командной строке `xcodebuild`. Для установки на физический iPhone выберите команду подписи в Xcode и задайте доступный HTTPS-адрес backend.

### Общий код и проверка сети

В `commonMain` находятся экраны Compose, навигация, состояния форм, валидация, модели REST и обработка ошибок. Android хранит состояние в ViewModel при пересоздании Activity. На iOS приложение открывает Compose UIViewController. Сессия остаётся в памяти приложения. На защите можно проследить действие «Создать встречу» от проверки формы до `POST /events`, открытия карточки и повторного чтения данных.

Для воспроизведения долгого запроса запустите на Mac промежуточный локальный сервер, который пропускает реальные ответы и задерживает ленту на 12 секунд:

```bash
python3 mobile/tools/delayed_api.py
```

Соберите Android с `-PsobralisApiUrl=http://10.0.2.2:8081` или iOS с `SOBRALIS_API_URL=http://localhost:8081`. При обновлении ленты видна загрузка и затем ошибка таймаута через 10 секунд. Выполните команду `kill -USR1 PID` из вывода скрипта, чтобы снять задержку, и нажмите «Повторить». Ответ придёт из того же backend. Для обычного показа используйте порт 8080.

## Веб-клиент

После запуска backend выполните из корня репозитория (Node.js 22.12+):

```bash
npm --prefix frontend ci
npm --prefix frontend run dev
```

Откройте [http://localhost:5173](http://localhost:5173). Vite проксирует запросы `/api/v1` на `http://127.0.0.1:8080`. Если REST слушает на другом адресе, задайте `SOBRALIS_API_TARGET` для процесса Vite. Для сборки выполните `npm --prefix frontend run build`. При размещении раздавайте `frontend/dist` и проксируйте `/api/v1` к backend с того же HTTPS-адреса.

Для проверки зарегистрируйте два аккаунта. Под первым создайте встречу с точным адресом, затем войдите под вторым и подайте заявку. Вернитесь в первый аккаунт и одобрите её в карточке встречи. Во втором аккаунте обновите карточку и проверьте статус и точный адрес. Уведомление о решении появляется асинхронно и доступно из меню аккаунта. Веб-клиент держит данные входа в памяти вкладки, поэтому после перезагрузки страницы нужно войти снова.

## Сервисы

| Проект | Ответственность |
| --- | --- |
| `mobile` | Нативные клиенты Android и iOS с общими экранами и REST-логикой |
| `frontend` | Веб-клиент на React и TypeScript, REST-прокси для локального запуска |
| `events-service` | Внешний REST, события и заявки, права, вместимость, outbox; вызывает остальные сервисы по gRPC |
| `users-service` | Аккаунты, регистрация, проверка email/пароля и профиль; JPA, отдельная БД |
| `notifications-service` | Kafka consumer, inbox, уведомления внутри приложения; R2DBC, отдельная БД, чтение по gRPC |
| `contracts` | Protobuf-контракты, общие ошибки и небольшой gRPC transport; не содержит общую бизнес-модель |
| `integration-tests` | Тесты трёх Spring-приложений, реальных gRPC, PostgreSQL и Kafka |

У каждого приложения свой Dockerfile и миграции. Событие и его заявки находятся в одной БД: проверка мест и решение остаются одной локальной транзакцией. Сервисы не читают бизнес-таблицы соседей.

## Что проверить через REST

Все пути ниже полные. Для JSON передавайте `Content-Type: application/json`. Защищённые запросы используют Basic Auth: email и пароль зарегистрированного пользователя. Отдельного `/login`, JWT и cookie-сессий нет.

| Метод | Путь | Действие |
| --- | --- | --- |
| POST | `/api/v1/users` | Регистрация: `email`, `name`, `password` |
| GET | `/api/v1/users/me` | Свой профиль |
| POST | `/api/v1/events` | Создать событие; необязательный `Idempotency-Key` для безопасного повтора |
| GET | `/api/v1/events?city=Москва&page=0&size=20` | Будущие активные события |
| GET | `/api/v1/events/{id}` | Карточка |
| POST | `/api/v1/events/{id}/cancel` | Отмена организатором, 204 |
| POST | `/api/v1/events/{id}/applications` | Подать заявку |
| GET | `/api/v1/events/{id}/applications` | Все заявки, только организатор |
| GET | `/api/v1/events/{id}/applications/me` | Своя заявка |
| PATCH | `/api/v1/events/{id}/applications/{applicationId}` | `{"status":"APPROVED"}` или `REJECTED` |
| POST | `/api/v1/events/{id}/applications/me/withdraw` | Отозвать заявку / выйти |
| GET | `/api/v1/notifications?page=0&size=20` | Свои уведомления о решении; появляются асинхронно |

Пример создания:

```json
{
  "title": "Настолки дома",
  "description": "Играем и знакомимся",
  "city": "Москва",
  "publicLocation": "Район метро Сокол",
  "latitude": 55.8,
  "longitude": 37.5,
  "privateAddress": "Адрес для одобренных участников",
  "startsAt": "2030-06-01T15:00:00Z",
  "capacity": 5
}
```

Нужен публичный адрес **или** обе координаты; можно передать оба варианта. `city` остаётся обязательным. Координаты публичные: не ставьте точку частного дома, если не хотите её раскрывать. Адрес без координат возвращается с `latitude: null`, `longitude: null`.

Ошибки возвращаются как `application/problem+json`: 400 — данные, 401 — вход, 403 — права, 404 — объект, 409 — конфликт, 503 — недоступная зависимость, 504 — downstream timeout. Бизнес-коды включают `EVENT_FULL`, `APPLICATION_ALREADY_EXISTS`, `APPLICATION_ALREADY_DECIDED`, `EVENT_CANCELLED`, `EVENT_STARTED`, `IDEMPOTENCY_KEY_REUSED`. Заголовок `X-Correlation-ID` возвращается клиенту и передаётся в gRPC и сообщения.

При timeout команды результат может быть уже сохранён. Создание события повторяйте с тем же `Idempotency-Key` и тем же телом. Для заявки/решения сначала прочитайте текущее состояние. Регистрация автоматически не повторяется: наличие аккаунта можно проверить через `/users/me`.

## Доставка уведомлений

Уведомления о решении появляются асинхронно. Гарантии outbox/inbox, порядок обработки и интерфейс будущих каналов описаны в [бизнес-логике](BUSINESS_LOGIC.md#6-уведомления).

Невалидные сообщения попадают в `application-decisions.v1.DLT`. После исправления обработчика корректное сообщение можно опубликовать повторно в исходный topic с теми же `messageId` и ключом `applicationId`: inbox не создаст повторный эффект для уже обработанного ID. Некорректное содержимое сначала нужно исправить.

## Локальная разработка

Учебный стенд не переносит аккаунты из прежней БД монолита. Пользователи регистрируются в users-service заново. Схемы БД сервисов создаёт и обновляет Flyway; Docker volumes сохраняются между запусками.

Для IDEA нужен JDK 21. У каждого сервиса свой `main`, конфигурация `users.yaml`, `events.yaml` или `notifications.yaml`. Пример переменных:

| Сервис | DB_USER | JDBC / R2DBC |
| --- | --- | --- |
| users | `users` | `DB_URL=jdbc:postgresql://localhost:15433/users` |
| events | `DB_USER` из `.env` | `DB_URL=jdbc:postgresql://localhost:15432/sobralis`, `R2DBC_URL=r2dbc:postgresql://localhost:15432/sobralis` |
| notifications | `notifications` | `DB_URL=jdbc:postgresql://localhost:15434/notifications`, `R2DBC_URL=r2dbc:postgresql://localhost:15434/notifications` |

Также передайте `DB_USER`, `DB_PASSWORD`, `SERVICE_TOKEN`, `KAFKA_BOOTSTRAP_SERVERS=localhost:19092`. Порты users-db/notifications-db по умолчанию наружу не опубликованы. Для IDEA предусмотрен `compose.dev.yaml`: сначала выполните `docker compose -f compose.yaml -f compose.dev.yaml up -d`, дождитесь миграций, затем остановите три приложения через `docker compose stop events-service users-service notifications-service` и запускайте их `main` в IDEA. БД и Kafka останутся в Docker. Spring не читает `.env` автоматически. Межсервисные адреса по умолчанию — `localhost:9091` и `localhost:9092`.

JPA и R2DBC имеют разные пулы и transaction manager. Корутинный publisher не изменяет бизнес-таблицы и не участвует в JPA-транзакциях. Coroutine gRPC-обработчики users-service целиком вызывают блокирующий сервис на ограниченном `Dispatchers.IO`; внутри JPA-транзакций нет смены потока.

## Проверки

```bash
./gradlew check bootJar
./gradlew ktlintFormat
```

В исходниках 23 автотеста. Для интеграционных тестов нужен запущенный Docker. Они создают отдельные БД и Kafka; обычные контейнеры проекта не используются. Отчёты находятся в `*/build/reports/tests/test/index.html`. `check` включает KtLint всех Kotlin-модулей, кроме сгенерированного кода. Та же команда выполняется в GitHub Actions.

На SIGTERM HTTP/gRPC прекращают приём запросов и ограниченно ждут активные операции; фоновые циклы прекращают захват новой работы, завершают текущую и закрываются до остановки Kafka-клиентов/пулов. Незавершённый outbox восстанавливается по lease, неподтверждённое сообщение — через Kafka и inbox. Compose даёт приложениям 40 секунд.

Compose рассчитан на локальную разработку. gRPC использует внутренний service token и plaintext в закрытой сети, Kafka — plaintext. Для внешнего размещения нужны TLS и настройка доверия между сервисами. При использовании HTTP Basic веб-клиент и его API должны быть доступны по HTTPS.
