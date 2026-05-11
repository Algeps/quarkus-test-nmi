# QuarkusTestNMI (No Method Inject)

**[WARNING]** If you have any remarks about the code, questions remaining, or any inquiries during your review, please
send them to the email: ***algeps@outlook.com***

This library provides the ability to test Quarkus applications in conjunction with other libraries that implement the
[InvocationInterceptor](https://junit.org/junit5/docs/snapshot/api/org.junit.jupiter.api/org/junit/jupiter/api/extension/InvocationInterceptor.html)
interface from `JUnit` (Example, [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer)).

### Use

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

### Problems

`Quarkus` tests have the capability to inject beans directly into
methods (https://quarkus.io/guides/testing-components#injection). In tests, `Quarkus` intercepts control from the
`JUnit` testing framework and does not pass control to other extensions down the processing chain.

To intercept control, the `QuarkusTestExtension` extends the interface
`org.junit.jupiter.api.extension.InvocationInterceptor`. In `QuarkusTestExtension`, the `interceptTestMethod` method
intercepts control the `JUnit` testing framework.

The `interceptTestMethod` method, implemented in the `QuarkusTestExtension` class, proceeds with further processing of
the test method (invoking `InvocationInterceptor.Invocation.proceed()`) only if the test method is an integration test
or is executed in a native environment. In a normal execution scenario, passing control to subsequent handlers is
skipped (invoking `Invocation Interceptor.Invocation.skip()`). The implemented Invocation Interceptor interface in
`QuarkusTestExtension` is used for injecting beans directly into the test method.

### Solution

#### Solution up to version `quarkus.test` 3.22

Inherit from the `QuarkusTestExtension` class and override the behavior of the method to always call the
`InvocationInterceptor.Invocation.proceed()` method.

If you create your custom annotation with your extension, `Quarkus` will not inject the test class into the application
context. To inject the bean into the context, you need to add a bean annotation above the class, such as `@Singleton`
from `Jakarta`.

You can add your custom annotation to the `Quarkus` application startup chain. Then, all beans annotated with the custom
annotation will be loaded into the context, and the `Jakarta` bean annotation will not be required. The
class [QuarkusTestExtension.TestBuildChainFunction](https://github.com/quarkusio/quarkus/blob/3.15.0/test-framework/junit5/src/main/java/io/quarkus/test/junit/QuarkusTestExtension.java#L1323)
adds additional steps to the application build process
using [ServiceLoader](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/ServiceLoader.html). The
following steps are necessary:

1) Implement the `io.quarkus.test.junit.build chain.TestBuildChainCustomizedProducer` interface, adding a build step in
   the produce method, specifying your custom annotation. The
   `io.quarkus.test.junit.build.chain.TestBuildChainCustomizerProducer` interface is known as
   an [SPI class](https://docs.oracle.com/javase/tutorial/sound/SPI-intro.html).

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

2) Add a service in the resources' directory. The services directory (META-INF/services) is located in the resources'
   directory. Create a file named `io.quarkus.test.junit.buildchain.TestBuildChainCustomizedProducer` and write one
   line into it: your implementation of the `io.quarkus.test.junit.buildchain.TestBuildChainCustomizerProducer`
   interface.

#### Solution from version `quarkus.test` 3.22

Starting with version `quarkus.test` 3.22, the class loading mechanism in tests has been completely redesigned
([details in the Quarkus blog](https://quarkus.io/blog/test-classloading-rewrite/),
[link to the commit in the source code](https://github.com/quarkusio/quarkus/commit/ac829ad7a69304c117aceebe2f111b18c202545b)).
The main change is that tests are executed in the same class loader as the main application, without the need to copy
objects.

To use the library with Quarkus version 3.22 and higher:

1) Follow steps 1-2 of the solution for versions below 3.22 (implementing `TestBuildChainCustomizerProducer` and adding
   *SPI*).

2) Implement the provider `io.quarkus.test.common.FacadeClassLoaderProvider`, which will load test classes
   its implemented extension. The logic of downloading the extension must be duplicated in this provider.
   `io.quarkus.test.junit.QuarkusTestExtension` from `io.quarkus.test.junit.classloading.FacadeClassLoader`. At this
   the moment of `io.quarkus.test.junit.classloading.FacadeClassLoader` does not provide any extensions other than
   implementing your provider via *SPI*`io.quarkus.test.common.FacadeClassLoaderProvider`.

3) Add in file `META-INF/services/io.quarkus.test.common.FacadeClassLoaderProvider` name of the implementation class
   `io.quarkus.test.common.FacadeClassLoaderProvider`.

The `QuarkusTestNMIExtension` class has been fully implemented and moved to the `io.quarkus.test.junit` directory,
in order to avoid depending on code changes in `io.quarkus.test.junit.QuarkusTestExtension`.

### Example of run

The description of usage examples can be found in [example](./example/README.md)

### Fast start

1) Clone this repository.
2) Build the library by running `mvn clean install` in the [quarkus-test-nmi](quarkus-test-nmi) directory.
3) Add the built dependency to your project:

   ```xml
   <dependency>
       <groupId>com.algeps.quarkus</groupId>
       <artifactId>quarkus-test-nmi</artifactId>
       <scope>test</scope>
       <version>3.30.0</version>
   </dependency>
   ```

4) Create a test class and annotate it with `@QuarkusTestNMI` instead of `@QuarkusTest`:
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
5) Running tests through the development environment

### SpringMockMVC equivalent

`Quarkus` plans to use `RestAssuredMockMvc`: https://github.com/quarkusio/quarkus/issues/50152
