package com.algeps.example;

import com.algeps.quarkus.test.nmi.QuarkusTestNMI;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static io.restassured.RestAssured.given;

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

    @ParameterizedTest
    @ValueSource(strings = {"fuzzing"})
    void helloEndpoint_should500_whenIncorrectData(String name) {
        given()
                .queryParam("name", name)
                .when()
                .get("/hello")
                .then()
                .statusCode(500);
    }

}
