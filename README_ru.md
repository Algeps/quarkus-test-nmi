# QuarkusTestNMI (No Method Inject)

**[ВНИМАНИЕ]** Если имеется какие-либо замечания по поводу кода, остались вопросы или в процессе ознакомления остались
вопросы, то просьба их направить на почту: ***algeps@outlook.com***

Данная библиотека предоставляет возможность тестировать приложения Quarkus совместно с другими библиотеками,
реализующими интерфейс `InvocationInterceptor` от `JUnit` (Например,
[Jazzer](https://github.com/CodeIntelligenceTesting/jazzer))

### Использование

```java

import com.algeps.quarkus.test.nmi.QuarkusTestNMI;
import org.junit.jupiter.api.Test;

@QuarkusTestNMI
public class TestClass {

    @Test
    void test() {
        assertTrue();
    }
}
```

### Проблематика

У тестов `Quarkus` имеется возможность внедрять бины прямо в
методы (https://quarkus.io/guides/testing-components#injection). Quarkus в тестах перехватывает управление тестовым
фреймворком `JUnit` и не передаёт управления другим расширениям дальше по цепочке обработки.

Для перехвата управления расширение `QuarkusTestExtension` расширяет интерфейс
`org.junit.jupiter.api.extension.InvocationInterceptor`. В `QuarkusTestExtension` метод `interceptTestMethod`
перехватывает управление фреймворка тестирования `JUnit`.

Метод `interceptTestMethod`, переопределённый в классе `QuarkusTestExtension` передаёт дальнейшую обработку тестового
метода (вызов метода `InvocationInterceptor.Invocation.proceed()`) только в случае, если тестовый метод является
интеграционным или выполняется в нативной среде. В обычном сценарии
выполнения, передача дальнейшим обработчикам пропускается (вызов метода `InvocationInterceptor.Invocation.skip()`).
Реализованный интерфейс `InvocationInterceptor` в `QuarkusTestExtension`, используется для внедрения бинов прямо в
тестовый метод.

### Решение

#### Решение до версии `quarkus.test` 3.22

Унаследываться от класса `QuarkusTestExtension`, переопределив поведения метода, чтобы он всегда вызывал метод
`InvocationInterceptor.Invocation.proceed()`.

Если создать свою аннотацию со своим расширением, то `Quarkus` не будет внедрять тестовый класс в контекст приложения.
Для внедрения бина в контекст необходимо добавить аннотацию бина над классом, например `@Singleton` из `Jakarta`.

Можно добавить в цепочку запуска приложения `Quarkus` свою аннотацию. Тогда все аннотированные с помощью кастомной
аннотации бины будут загружены в контекст и аннотация бина из `jakarta` не потребуется.
Класс [QuarkusTestExtension.TestBuildChainFunction](https://github.com/quarkusio/quarkus/blob/3.15.0/test-framework/junit5/src/main/java/io/quarkus/test/junit/QuarkusTestExtension.java#L1323)
добавляет дополнительные шаги сборки приложения
через [ServiceLoader](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/ServiceLoader.html).
Необходимо выполнить следующие шаги:

1) Реализовать интерфейс `io.quarkus.test.junit.buildchain.TestBuildChainCustomizerProducer`, добавив в метод `produce`
   шаг сборки, с указанием своей аннотации. Интерфейс
   `io.quarkus.test.junit.buildchain.TestBuildChainCustomizerProducer`
   называется [классом SPI](https://docs.oracle.com/javase/tutorial/sound/SPI-intro.html).

```java
import io.quarkus.builder.BuildChainBuilder;
import io.quarkus.builder.BuildStep;
import io.quarkus.deployment.builditem.TestAnnotationBuildItem;
import io.quarkus.test.junit.buildchain.TestBuildChainCustomizerProducer;
import org.jboss.jandex.Index;

import java.util.function.Consumer;

public class YourCustomBuildChainCustomizerProducer implements TestBuildChainCustomizerProducer {
    @Override
    public Consumer<BuildChainBuilder> produce(Index testClassesIndex) {

        return buildChainBuilder -> {
            BuildStep buildStep =
                    (buildContext) ->
                            buildContext.produce(
                                    new TestAnnotationBuildItem(YourCustomAnnotation.class.getName()));

            buildChainBuilder.addBuildStep(buildStep).produces(TestAnnotationBuildItem.class).build();
        };
    }
}

```

2) Добавить в директорию ресурсов сервис. Директория сервисов (`META-INF/services`) находится в директории ресурсов.
   Создать файл `io.quarkus.test.junit.buildchain.TestBuildChainCustomizerProducer`  и записать туда одну строку:
   свою реализацию интерфейса `io.quarkus.test.junit.buildchain.TestBuildChainCustomizerProducer`.

#### Решение от версии `quarkus.test` 3.22

Начиная с версии `quarkus.test` 3.22, механизм загрузки классов в тестах был полностью переработан
([подробности в блоге Quarkus](https://quarkus.io/blog/test-classloading-rewrite/),
[ссылка на коммит изменений в исходном коде](https://github.com/quarkusio/quarkus/commit/ac829ad7a69304c117aceebe2f111b18c202545b)).
Основное измеение - выполнение тестов в том же загрузчике классов, что и основное приложение, без необходимости
копирования объектов.

Для использования библиотеки с версией Quarkus 3.22 и выше:

1) Выполнить шаги 1-2 из решения для версий ниже 3.22 (реализация `TestBuildChainCustomizerProducer` и добавление
   *SPI*).

2) Реализовать провайдер `io.quarkus.test.common.FacadeClassLoaderProvider`, который будет загружать тестовые классы
   своего реализованного расширения. В данном провайдере должна дублироваться логика загрузки расширения
   `io.quarkus.test.junit.QuarkusTestExtension` из `io.quarkus.test.junit.classloading.FacadeClassLoader`. На данный
   момент `io.quarkus.test.junit.classloading.FacadeClassLoader` не предоставляет каких-либо расширений для кроме
   реализации своего провайдера через *SPI* `io.quarkus.test.common.FacadeClassLoaderProvider`.

3) Добавить в файл `META-INF/services/io.quarkus.test.common.FacadeClassLoaderProvider` наименование класса реализации
   `io.quarkus.test.common.FacadeClassLoaderProvider`.

Класс `QuarkusTestNMIExtension` был полностью реализован и перенесён в директорию `io.quarkus.test.junit`,
чтобы не зависеть от изменений кода в `io.quarkus.test.junit.QuarkusTestExtension`.

### Пример запуска

Описание примеров использования находиться в [example](./example/README.md)

### Быстрый старт

1) Склонировать данный репозиторий
2) Собрать бибилиотеку, выполнив `mvn clean install` в директории [quarkus-test-nmi](quarkus-test-nmi).
3) Подключить к своему проекту собранную зависимость:
   ```xml
   <dependency>
      <groupId>com.algeps.quarkus</groupId>
      <artifactId>quarkus-test-nmi</artifactId>
      <scope>test</scope>
      <version>3.30.0</version>
   </dependency>
   ```
4) Создайте тестовый класс и аннотируйте его аннотаций `@QuarkusTestNMI` вместо `@QuarkusTest`:
   ```java
   @QuarkusTestNMI
   class GreetingResourceTest {

      @Test
      void testHelloEndpoint(FuzzedDataProvider fuzzedDataProvider) {
              given()
                      .queryParam("name", fuzzedDataProvider.consumeRemainingAsString())
                      .when()
                      .get("/hello")
                      .then()
                      .statusCode(200);
      }
   }
   ```
5) Запуск тестов через среду разработки

### SpringMockMVC аналог

У `Quarkus` планируется `RestAssuredMockMvc`: https://github.com/quarkusio/quarkus/issues/50152
