package com.algeps.example;

import com.algeps.quarkus.test.nmi.QuarkusTestNMI;
import com.code_intelligence.jazzer.api.BugDetectors;
import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.api.SilentCloseable;
import com.code_intelligence.jazzer.junit.FuzzTest;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import org.junit.jupiter.api.BeforeEach;

import static io.restassured.RestAssured.given;

@QuarkusTestNMI
class GreetingResourceFuzzTest {

    @BeforeEach
    void setUp() {
        HttpClientConfig httpClientConfig = RestAssured.config().getHttpClientConfig().reuseHttpClientInstance();
        RestAssured.config = RestAssured.config()
                .httpClient(httpClientConfig);
    }

    @FuzzTest(maxDuration = "10m")
    void testHelloEndpoint(FuzzedDataProvider fuzzedDataProvider) {
        try (SilentCloseable ignored = BugDetectors.allowNetworkConnections()) {
            given()
                    .queryParam("name", fuzzedDataProvider.consumeRemainingAsString())
                    .when()
                    .get("/hello")
                    .then()
                    .statusCode(200);
        }
    }

    @FuzzTest(maxDuration = "10m")
    void testHelloEndpoint(@NotNull String value) {
        try (SilentCloseable ignored = BugDetectors.allowNetworkConnections()) {
            given()
                    .queryParam("name", value)
                    .when()
                    .get("/hello")
                    .then()
                    .statusCode(200);
        }
    }
}