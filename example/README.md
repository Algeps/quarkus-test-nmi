# Example use QuarkusTestNMI

## Example for simple (not context) test

For use annotation `@QuarkusTestNMI` you need to:

1) Add dependency:
    ```xml
    <dependency>
        <groupId>com.algeps.quarkus</groupId>
        <artifactId>quarkus-test-nmi</artifactId>
        <scope>test</scope>
        <version>3.30.0</version>
    </dependency>
    ```
2) Add `@QuarkusTestNMI` annotation in test class and run test:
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

## Example of integration with the `Jazzer` library

[Jazzer](https://github.com/CodeIntelligenceTesting/jazzer)

To run tests using the `Jazzer` library, you need to:

1) Add `jazzer` dependency:
   ```xml
   <dependency>
       <groupId>com.code-intelligence</groupId>
       <artifactId>jazzer-junit</artifactId>
       <scope>test</scope>
       <version>0.29.1</version>
   </dependency>
   ```

2) By default, `Quarkus` tests run for a maximum of 10 minutes. To remove this restriction, set
   the `quarkus.test.hang-detection-timeout` property to a high value in `application.properties`. Also, it is necessary
   to load `Jazzer` artifacts via the parent `ClassLoader` (without this, `QuarkusClassLoader` can
   isolate/reload the `Jazzer` classes, which leads to the loss of the native state of libFuzzer and crashes in
   `jazzer_driver.dll`).

   Example `applicaion.properties`:
   ```properties
   quarkus.test.hang-detection-timeout=1000m
   quarkus.class-loading.parent-first-artifacts=com.code-intelligence:jazzer-junit,com.code-intelligence:jazzer-api,com.code-intelligence:jazzer
   ```

3) Write a test with the `@FuzzTest` annotation by adding the `@QuarkusTestNMI` annotation above the class:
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

### Important: Solution to the problem  `Address already in use: getsockopt`

You need to add the `setUp()` method from the example above.
Description:
`Quarkus` + `Jazzer` runs multiple test iterations in a single process. Without `reuseHttpClientInstance()`, each
`RestAssured` call creates a new HTTP client that tries to bind a new ephemeral port -> quickly
exhausts ports -> `BindException`.

### Important: configuration IDEA to prevent OOM

You need to turn off the `Print async for stack trace exception` function, as IDEA collects async stacks for each
exception:

Settings -> Build, Execution, Deployment -> Debugger -> Data Views -> Java <br>
☐ Print async for stack trace exception

