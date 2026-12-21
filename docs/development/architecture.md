# Архитектура

## Навигация и состояние

[SearchActivity](../../app/src/main/java/com/simad/global_search/SearchActivity.kt) принимает внешние вызовы и открывает [SearchWindowActivity](../../app/src/main/java/com/simad/global_search/SearchWindowActivity.kt) в отдельной задаче с параметрами запроса. В недавних остаётся только задача с экраном поиска. Возврат через её карточку минует точку входа. SearchWindowActivity передаёт запрос в [AppNavigation](../../app/src/main/java/com/simad/global_search/navigation/AppNavigation.kt). Корневой стек Navigation 3 содержит поиск и настройки. Вложенным стеком страниц настроек управляет [SettingsNavigation](../../app/src/main/java/com/simad/global_search/feature/settings/ui/SettingsNavigation.kt).

У каждой записи поиска своя [SearchViewModel](../../app/src/main/java/com/simad/global_search/feature/search/presentation/SearchViewModel.kt). Она обрабатывает события экрана и собирает запрос, результаты и секции в [SearchUiState](../../app/src/main/java/com/simad/global_search/feature/search/presentation/SearchUiState.kt). Маршрут связывает это состояние с Compose и Android. [Карта экрана поиска](search-ui.md).

## Как запрос превращается в выдачу

1. [SearchCoordinator](../../app/src/main/java/com/simad/global_search/feature/search/engine/SearchCoordinator.kt) выбирает провайдеры по источнику и настройкам сессии. При смене сессии `flatMapLatest` отменяет предыдущую подписку.
2. [SearchEngine](../../app/src/main/java/com/simad/global_search/feature/search/engine/SearchEngine.kt) запускает выбранные провайдеры в отдельных корутинах и объединяет их обновления по источнику. Ошибка провайдера записывается в состояние этого источника.
3. Провайдер описывает действие результата через `ResultAction`. За запуск Android-приложений и системных intent отвечает [SearchResultExecutor](../../app/src/main/java/com/simad/global_search/feature/search/execution/SearchResultExecutor.kt).

Для нового источника реализуй [SearchProvider](../../app/src/main/java/com/simad/global_search/feature/search/model/SearchProvider.kt) и зарегистрируй его в [SearchProviderModule](../../app/src/main/java/com/simad/global_search/feature/search/di/SearchProviderModule.kt). Правила нормализации и ранжирования лежат в `core/search`, вычисления и конверсии — в `core/math`. [Реализация внешних сервисов](search-services.md).

## Поиск по СМС

[SmsRepository](../../app/src/main/java/com/simad/global_search/data/sms/SmsRepository.kt) читает входящие и отправленные СМС из системного провайдера во время поиска. Результаты содержат фрагменты сообщений и остаются в памяти. При открытии СМС приложение не записывает запрос и результат в историю, а экспорт содержит только настройки источника. [SmsContactDirectory](../../app/src/main/java/com/simad/global_search/data/sms/SmsContactDirectory.kt) переиспользует справочник номеров между запросами. Он обновляется при изменении адресной книги и доступен только при разрешениях на СМС и контакты, независимо от включения источника «Контакты». Отмена поиска передаётся системному провайдеру.

Android ограничивает выдачу разрешения READ_SMS. На Android 10 и выше установщик должен разрешить выдачу этого разрешения. Проверка разрешения во время поиска и перед открытием результата не зависит от способа установки. [Документация Android](https://developer.android.com/reference/android/Manifest.permission#READ_SMS)

## Данные и настройки

| Задача | Где менять |
| --- | --- |
| Индексация данных устройства | Репозитории в `data/apps`, `data/contacts`, `data/calendar` и `data/files` ведут свои индексы. [AndroidDeviceDataRepository](../../app/src/main/java/com/simad/global_search/data/device/AndroidDeviceDataRepository.kt) объединяет их состояния. |
| Разрешения Android и папки | [SearchAccessCoordinator](../../app/src/main/java/com/simad/global_search/platform/access/SearchAccessCoordinator.kt) связывает запросы доступа с Activity. За выбор и сохранение индексируемых папок отвечает [IndexedFolders](../../app/src/main/java/com/simad/global_search/data/files/IndexedFolders.kt). [Сценарии доступа](../specs/search-access.md). |
| Хранение и перенос настроек | [PreferencesRepository](../../app/src/main/java/com/simad/global_search/data/preferences/PreferencesRepository.kt) предоставляет состояние настроек, [PreferencesCodec](../../app/src/main/java/com/simad/global_search/data/preferences/PreferencesCodec.kt) читает сохранённые версии модели, [SettingsTransfer](../../app/src/main/java/com/simad/global_search/data/preferences/SettingsTransfer.kt) отвечает за импорт и экспорт JSON. |
| Добавление настройки | Поисковые цели описаны в [SettingsCatalog](../../app/src/main/java/com/simad/global_search/feature/settings/catalog/SettingsCatalog.kt), страницы собирает [SettingsGraph](../../app/src/main/java/com/simad/global_search/feature/settings/ui/SettingsGraph.kt). Изменения модели настроек находятся в [SettingsChanges](../../app/src/main/java/com/simad/global_search/feature/settings/presentation/SettingsChanges.kt). |

Настройки Global Search 0.1.0 используют формат JSON со значением `schemaVersion: 2`. Импорт проверяет обязательные поля этой схемы, включая вложенные настройки. Необязательные данные сервисов, например значки и локализованные названия, могут отсутствовать. Если файл не удалось прочитать, приложение предлагает проверить доступ. Отсутствие или неверный тип поля `schemaVersion` означает некорректный экспорт. Для другой версии схемы приложение сообщает, что формат не поддерживается. При любой ошибке можно заново выбрать файл. При успешной проверке SettingsImportPage показывает отличия от текущих настроек и последствия для доступа к папкам. Замену настроек нужно подтвердить после успешной проверки. История и счётчики использования хранятся отдельно. При правке локальной записи текущей или более новой схемы сохраняются неизвестные поля.

Инструкции по сборке и измерениям находятся в [руководстве по проверкам](performance.md).
