# Анимации поисковой выдачи

Ожидаемое поведение при замене результата, прерывании перехода и смене подписи описано в [спецификации анимаций](../specs/search-motion.md). Для изменений прокрутки и положения выдачи см. [спецификацию интерфейса](../specs/search-ui.md).

| Что меняется | Где реализовано |
| --- | --- |
| Положение секций | [SearchSectionMotion](../../app/src/main/java/com/simad/global_search/feature/search/ui/animations/SearchSectionMotion.kt) связывает сетку с [SearchPlacementMotion](../../app/src/main/java/com/simad/global_search/feature/search/ui/animations/SearchPlacementMotion.kt). Последний хранит геометрию раскладки и рассчитывает смещения. |
| Появление и исчезновение ячеек | [SearchItemVisibility](../../app/src/main/java/com/simad/global_search/feature/search/ui/animations/SearchItemVisibility.kt) ведёт прозрачность по ключам. Параметры угасания и модификатор элемента находятся в [SearchGridMotion](../../app/src/main/java/com/simad/global_search/feature/search/ui/animations/SearchGridMotion.kt). |
| Текст в карточке | [AnimatedText](../../app/src/main/java/com/simad/global_search/ui/AnimatedText.kt) использует переходы из пакета `ui/textmotion`. |
| Появление ответа в калькуляторе | [ExpressionMotion](../../app/src/main/java/com/simad/global_search/feature/search/ui/animations/ExpressionMotion.kt) рассчитывает прогресс раскрытия и соединения поверхностей. |

Для проверки промежуточных кадров используй [SearchResultsGridMotionTest](../../app/src/androidTest/java/com/simad/global_search/SearchResultsGridMotionTest.kt) и [AnimatedTextMotionTest](../../app/src/androidTest/java/com/simad/global_search/AnimatedTextMotionTest.kt). В Compose-тесте останови автоматические часы и сравнивай кадры во время перехода, включая момент его прерывания.
