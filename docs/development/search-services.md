# Внешние поисковые сервисы

[SearchServiceCatalog](../../app/src/main/java/com/simad/global_search/core/settings/SearchServiceCatalog.kt) задаёт встроенные сервисы. Модель [SearchService](../../app/src/main/java/com/simad/global_search/core/settings/SearchService.kt) хранит название, назначение и признак включения. Миграция старых полей `engine` и `engines` находится в [PreferencesCodec](../../app/src/main/java/com/simad/global_search/data/preferences/PreferencesCodec.kt).

[WebSearchProvider](../../app/src/main/java/com/simad/global_search/feature/search/providers/web/WebSearchProvider.kt) строит действия для включённых и валидных сервисов. Для URL-шаблона [WebTemplates](../../app/src/main/java/com/simad/global_search/core/settings/WebTemplates.kt) проверяет HTTPS, наличие хоста и подстановки `{query}`, отсутствие данных пользователя в URL. Перед подстановкой провайдер кодирует запрос через `Uri.encode`.

[SearchResultExecutor](../../app/src/main/java/com/simad/global_search/feature/search/execution/SearchResultExecutor.kt) выполняет действие по типу назначения:

- Для запроса в формате имени пакета RuStore сначала получает ссылку на карточку приложения. Если её не удаётся открыть, используется поисковый URL в браузере.
- Для ChatGPT используется `ACTION_SEND` с пакетом `com.openai.chatgpt`. Если передача текста недоступна, установленное приложение открывается с копированием запроса в буфер.
- Для выбранного пользователем приложения запрос копируется в буфер, затем запускается сохранённый Android-компонент.

Иконки плиток отрисовывает [SearchServiceIcon](../../app/src/main/java/com/simad/global_search/ui/components/SearchServiceIcon.kt). [Правила переходов в выдаче](../specs/search-motion.md).
