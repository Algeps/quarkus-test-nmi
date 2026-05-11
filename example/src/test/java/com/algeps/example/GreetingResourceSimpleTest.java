package com.algeps.example;

import com.code_intelligence.jazzer.junit.FuzzTest;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import org.junit.jupiter.api.Assertions;

class GreetingResourceSimpleTest {

    @FuzzTest(maxDuration = "10m")
    void testHelloEndpoint(@NotNull String value) {
        if (value.equals("fuzzing")) {
            Assertions.fail();
        }
    }

}
