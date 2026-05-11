# Пример использования QuarkusTestNMI

## Пример использования для обычных тестов

Для использования аннотации `@QuarkusTestNMI` необходимо:

1) Подключить зависимость к проекту:
    ```xml
    <dependency>
        <groupId>com.algeps.quarkus</groupId>
        <artifactId>quarkus-test-nmi</artifactId>
        <scope>test</scope>
        <version>3.30.0</version>
    </dependency>
    ```
2) Поставить аннотацию `@QuarkusTestNMI` над классом и запустить тесты:
   ```java
   @QuarkusTestNMI
   class GreetingResourceTest {

      @ParameterizedTest
      @ValueSource(strings = {"", "name", "hello_world_name"})
      void helloEndpoint_should200_whenCorrectData(String name) {
          given()
                  .queryParam("name", name)
                  .when()
                  .get("/hello")
                  .then()
                  .statusCode(200);
      }
   }
   ```

## Пример интеграции с библиотекой Jazzer

[Jazzer](https://github.com/CodeIntelligenceTesting/jazzer)

Для запуска тестов с использованием библиотеки `Jazzer` необходимо:

1) Подключить зависимость:
   ```xml
   <dependency>
       <groupId>com.code-intelligence</groupId>
       <artifactId>jazzer-junit</artifactId>
       <scope>test</scope>
       <version>0.29.1</version>
   </dependency>
   ```
2) По умолчанию тесты `Quarkus` выполняются максимум 10 минут. Чтобы убрать это ограничение необходимо выставить
   в `application.properties` большое значение свойства `quarkus.test.hang-detection-timeout`. Также, необходимо
   загружать артефакты `Jazzer` через родительский `ClassLoader` (без этого `QuarkusClassLoader` может
   изолировать/перезагружать классы `Jazzer`, что приводит к потере нативного состояния libFuzzer и крашам в
   `jazzer_driver.dll`).

   Пример конфигурации `applicaion.properties`:
   ```properties
   quarkus.test.hang-detection-timeout=1000m
   quarkus.class-loading.parent-first-artifacts=com.code-intelligence:jazzer-junit,com.code-intelligence:jazzer-api,com.code-intelligence:jazzer
   ```

3) Написать тест с аннотацией `@FuzzTest`, добавив аннотацию `@QuarkusTestNMI` над классом:
   ```java
   @QuarkusTestNMI
   class GreetingResourceFuzzTest {

      @BeforeEach
      void setUp() {
        HttpClientConfig httpClientConfig = RestAssured.config().getHttpClientConfig().reuseHttpClientInstance();
        RestAssured.config = RestAssured.config()
                .httpClient(httpClientConfig);
      }

      @FuzzTest(maxDuration = "10m")
      void testHelloEndpoint(@NotNull FuzzedDataProvider fuzzedDataProvider) {
          try (SilentCloseable ignored = BugDetectors.allowNetworkConnections()) {
              given()
                      .queryParam("name", fuzzedDataProvider.consumeRemainingAsString())
                      .when()
                      .get("/hello")
                      .then()
                      .statusCode(200);
          }
      }
   }
   ```

### Важно: решение проблемы `Address already in use: getsockopt`

Необходимо добавить метод `setUp()` из примера выше.
Описание:
`Quarkus` + `Jazzer` запускают множество итераций теста в одном процессе. Без `reuseHttpClientInstance()` каждый
вызов `RestAssured` создаёт новый HTTP-клиент, который пытается забиндить новый ephemeral порт -> быстро
исчерпываются порты -> `BindException`.

### Важно: настройка IDEA для предотвращения OOM

Необходимо выключить фнукцию `Print async for stack trace exception`, так как IDEA собирает
async-стеки для каждого исключения:

Settings -> Build, Execution, Deployment -> Debugger -> Data Views -> Java <br>
☐ Print async for stack trace exception
