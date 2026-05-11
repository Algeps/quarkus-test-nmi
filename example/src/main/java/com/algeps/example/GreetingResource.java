package com.algeps.example;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jboss.resteasy.reactive.RestQuery;

import java.util.Objects;

@Path("/hello")
public class GreetingResource {

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public String hello(@RestQuery("name") String name) {
        if (Objects.equals(name, "fuzzing")) {
            throw new RuntimeException();
        }
        return "Hello from Quarkus REST to " + name;
    }
}
