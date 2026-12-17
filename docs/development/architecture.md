# Архитектура

## Навигация и состояние

[SearchActivity](../../app/src/main/java/com/simad/global_search/SearchActivity.kt) принимает системные intent и передаёт запрос запуска в [AppNavigation](../../app/src/main/java/com/simad/global_search/navigation/AppNavigation.kt). Корневой стек Navigation 3 содержит поиск и настройки. Вложенным стеком страниц настроек управляет [SettingsNavigation](../../app/src/main/java/com/simad/global_search/feature/settings/ui/SettingsNavigation.kt).

У каждой записи поиска своя [SearchViewModel](../../app/src/main/java/com/simad/global_search/feature/search/presentation/SearchViewModel.kt). Она обрабатывает события экрана и собирает запрос, результаты и секции в [SearchUiState](../../app/src/main/java/com/simad/global_search/feature/search/presentation/SearchUiState.kt). Маршрут связывает это состояние с Compose и Android. [Карта экрана поиска](search-ui.md).

## Как запрос превращается в выдачу

1. [SearchCoordinator](../../app/src/main/java/com/simad/global_search/feature/search/engine/SearchCoordinator.kt) выбирает провайдеры по источнику и настройкам сессии. При смене сессии `flatMapLatest` отменяет предыдущую подписку.
2. [SearchEngine](../../app/src/main/java/com/simad/global_search/feature/search/engine/SearchEngine.kt) запускает выбранные провайдеры в отдельных корутинах и объединяет их обновления по источнику. Ошибка провайдера записывается в состояние этого источника.
3. Провайдер описывает действие результата через `ResultAction`. За запуск Android-приложений и системных intent отвечает [SearchResultExecutor](../../app/src/main/java/com/simad/global_search/feature/search/execution/SearchResultExecutor.kt).

Для нового источника реализуй [SearchProvider](../../app/src/main/java/com/simad/global_search/feature/search/model/SearchProvider.kt) и зарегистрируй его в [SearchProviderModule](../../app/src/main/java/com/simad/global_search/feature/search/di/SearchProviderModule.kt). Правила нормализации и ранжирования лежат в `core/search`, вычисления и конверсии — в `core/math`. [Реализация внешних сервисов](search-services.md).

## Данные и настройки

| Задача | Где менять |
| --- | --- |
| Индексация данных устройства | Репозитории в `data/apps`, `data/contacts`, `data/calendar` и `data/files` ведут свои индексы. [AndroidDeviceDataRepository](../../app/src/main/java/com/simad/global_search/data/device/AndroidDeviceDataRepository.kt) объединяет их состояния. |
| Разрешения Android и папки | [SearchAccessCoordinator](../../app/src/main/java/com/simad/global_search/platform/access/SearchAccessCoordinator.kt) связывает запросы доступа с Activity. За выбор и сохранение индексируемых папок отвечает [IndexedFolders](../../app/src/main/java/com/simad/global_search/data/files/IndexedFolders.kt). [Сценарии доступа](../specs/search-access.md). |
| Хранение и перенос настроек | [PreferencesRepository](../../app/src/main/java/com/simad/global_search/data/preferences/PreferencesRepository.kt) предоставляет состояние настроек, [PreferencesCodec](../../app/src/main/java/com/simad/global_search/data/preferences/PreferencesCodec.kt) читает сохранённые версии модели, [SettingsTransfer](../../app/src/main/java/com/simad/global_search/data/preferences/SettingsTransfer.kt) отвечает за импорт и экспорт JSON. |
| Добавление настройки | Поисковые цели описаны в [SettingsCatalog](../../app/src/main/java/com/simad/global_search/feature/settings/catalog/SettingsCatalog.kt), страницы собирает [SettingsGraph](../../app/src/main/java/com/simad/global_search/feature/settings/ui/SettingsGraph.kt). Изменения модели настроек находятся в [SettingsChanges](../../app/src/main/java/com/simad/global_search/feature/settings/presentation/SettingsChanges.kt). |

Инструкции по сборке и измерениям находятся в [руководстве по проверкам](performance.md).

## Выбор глобального поиска

[DefaultSearchViewModel](../../app/src/main/java/com/simad/global_search/feature/defaultsearch/DefaultSearchViewModel.kt) проверяет текущего поставщика и доступные системные экраны при открытии справки из настроек. Состояние открытой справки восстанавливается после пересоздания Activity и сбрасывается при новом системном запросе.

[DefaultSearchSystem](../../app/src/main/java/com/simad/global_search/feature/defaultsearch/DefaultSearchSystem.kt) определяет текущий HOME через `ACTION_MAIN` и `CATEGORY_HOME`. Для штатного лаунчера Xiaomi приложение открывает доступный экспортированный обработчик `ACTION_APPLICATION_PREFERENCES` из того же пакета. Если обработчика нет или Android отклоняет запуск, приложение показывает путь к поставщику поиска вручную. Наличие пункта и список поставщиков зависят от прошивки. [Android Intent](https://developer.android.com/reference/android/content/Intent#ACTION_APPLICATION_PREFERENCES), [Справка Xiaomi](https://www.mi.com/global/support/article/KA-33179/)

На остальных устройствах приложение ищет обработчик `ACTION_SEARCH_SETTINGS` в пакете системных настроек. При отсутствии прямого маршрута ручной пункт показывает пояснение. Системного провайдера Android приложение проверяет через `SearchManager.getGlobalSearchActivity()`. Выбор поставщика рабочего стола в HyperOS этим API не проверяется. [Android Settings](https://developer.android.com/reference/android/provider/Settings#ACTION_SEARCH_SETTINGS), [Android SearchManager](https://developer.android.com/reference/android/app/SearchManager#getGlobalSearchActivity())
