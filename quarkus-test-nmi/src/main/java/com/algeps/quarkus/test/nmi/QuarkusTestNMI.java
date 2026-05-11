package com.algeps.quarkus.test.nmi;

import java.lang.annotation.*;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;

import io.quarkus.test.junit.QuarkusTestNMIExtension;

@ExtendWith({ QuarkusTestNMIExtension.class })
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE })
@Tag("com.algeps.quarkus.test.nmi.QuarkusTestNMI")
public @interface QuarkusTestNMI {
}
