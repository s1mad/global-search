# Экран поиска

[SearchRoute](../../app/src/main/java/com/simad/global_search/feature/search/ui/SearchRoute.kt) получает состояние от ViewModel, подключает обработчики действий и передаёт данные экрану. [SearchUiState](../../app/src/main/java/com/simad/global_search/feature/search/presentation/SearchUiState.kt) подготавливает секции для отображения. Их представление описано в [SearchSections](../../app/src/main/java/com/simad/global_search/feature/search/presentation/SearchSections.kt).

| Часть экрана | Реализация |
| --- | --- |
| Поле ввода | [SearchEditor](../../app/src/main/java/com/simad/global_search/feature/search/ui/input/SearchEditor.kt) связывает текст, выделение и команды IME. [SearchScreenState](../../app/src/main/java/com/simad/global_search/feature/search/ui/state/SearchScreenState.kt) хранит выделение и состояние области результатов. |
| Сетка | [SearchResultsGrid](../../app/src/main/java/com/simad/global_search/feature/search/ui/SearchResultsGrid.kt) создаёт `LazyVerticalGrid`. [SearchElementsSection](../../app/src/main/java/com/simad/global_search/feature/search/ui/SearchElementsSection.kt) добавляет элементы секций, [SearchResultSlots](../../app/src/main/java/com/simad/global_search/feature/search/ui/layout/SearchResultSlots.kt) сопоставляет строки и плитки с ячейками предыдущей раскладки. |
| Выбор и прокрутка | [SearchViewportState](../../app/src/main/java/com/simad/global_search/feature/search/ui/state/SearchViewportState.kt) хранит ID выбранного результата и выполняет запросы прокрутки по раскладке сетки. |
| Жесты в выдаче | [PullForSettings](../../app/src/main/java/com/simad/global_search/feature/search/ui/gestures/PullForSettings.kt) обрабатывает свайп вниз с открывающейся или открытой клавиатурой из любой позиции сетки и свайп вверх у поля при любой видимости клавиатуры. [SearchImeDismissal](../../app/src/main/java/com/simad/global_search/feature/search/ui/input/SearchImeDismissal.kt) перемещает системную клавиатуру за пальцем и завершает анимацию после отпускания или отмены. |
| Переходы | [Устройство анимаций](search-motion.md). |

Порядок секций, реакция клавиатуры, раскрытие и восстановление состояния описаны в [спецификации интерфейса](../specs/search-ui.md). Для действий с защищёнными данными см. [сценарии доступа](../specs/search-access.md).
