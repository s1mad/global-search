# Сборка и измерения

Настройки R8, подписи и вариантов приложения находятся в [app/build.gradle.kts](../../app/build.gradle.kts). CI выполняет `./gradlew check :app:assembleRelease`. Вариант `release` собирается без подписи, а `uiTest` использует отладочный ключ и дополнительные правила R8 для Compose-тестов.

Вариант `debug` устанавливается рядом с основной версией под именем Global Search Debug. Идентификатор приложения и цель ярлыка поиска для него — `com.simad.global_search.debug`. `uiTest` устанавливается как `com.simad.global_search.test` под именем Global Search Test. У `release` остаётся `com.simad.global_search`. Данные и разрешения каждой установки хранятся отдельно.

Для изолированной проверочной сборки задай оба свойства, например `-PreviewApplicationId=com.example.review -PreviewAppName="GS Review"`. Они меняют базовый идентификатор и название установки; `debug` и `uiTest` добавляют к идентификатору `.debug` и `.test`, а к названию — `Debug` и `Test`. Ярлык поиска и файловый provider используют итоговый идентификатор. Для тестов производительности передай те же свойства при сборке модуля `benchmark`, чтобы он запускал нужную установку. Без свойств release не меняется.

## Проверка на устройстве

Для Compose-тестов на выделенном Pixel укажи serial устройства:

```sh
ANDROID_SERIAL=SERIAL ./gradlew -PtestBuildType=uiTest :app:connectedUiTestAndroidTest
```

[ReleaseSmokeTest](../../benchmark/src/main/java/com/simad/global_search/benchmark/ReleaseSmokeTest.kt) запускается отдельным процессом и проверяет установленный подписанный APK. Для [поискового сценария](../../benchmark/src/main/java/com/simad/global_search/benchmark/SearchJourneys.kt) нужны английские названия приложений Settings, Camera и YouTube.

```sh
./gradlew :benchmark:assembleBenchmarkRelease
adb -s SERIAL install -r /path/to/signed-release.apk
adb -s SERIAL install -r benchmark/build/outputs/apk/benchmarkRelease/benchmark-benchmarkRelease.apk
adb -s SERIAL shell am instrument -w -r \
  -e class com.simad.global_search.benchmark.ReleaseSmokeTest \
  com.simad.global_search.benchmark/androidx.test.runner.AndroidJUnitRunner
```

## Baseline Profile

[Генератор](../../benchmark/src/main/java/com/simad/global_search/benchmark/BaselineProfileGenerator.kt) записывает запуск и поисковый сценарий. Сборка использует [профили из репозитория](../../app/src/release/generated/baselineProfiles/). Чтобы обновить их на подключённом устройстве:

```sh
ANDROID_SERIAL=SERIAL ./gradlew :app:generateReleaseBaselineProfile \
  -Pandroid.testInstrumentationRunnerArguments.class=com.simad.global_search.benchmark.BaselineProfileGenerator
./gradlew :app:assembleRelease
```

## Macrobenchmark

[SearchBenchmarks](../../benchmark/src/main/java/com/simad/global_search/benchmark/SearchBenchmarks.kt) измеряет время первого кадра холодного запуска и время кадров поискового сценария в двух режимах компиляции: без предварительной компиляции и с Baseline Profile.

```sh
ANDROID_SERIAL=SERIAL ./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.simad.global_search.benchmark.SearchBenchmarks
```

Для запуска на эмуляторе добавь `-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR`. Результаты и трассировки находятся в `benchmark/build/outputs/`. Для сравнения производительности релизов используй одно и то же физическое устройство.
