/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.citrusframework.openapi.integration;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.api.openapi.AutoFillType;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.http.client.HttpClient;
import org.citrusframework.http.client.HttpClientBuilder;
import org.citrusframework.http.server.HttpServer;
import org.citrusframework.http.server.HttpServerBuilder;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.openapi.OpenApiSpecification;
import org.citrusframework.openapi.integration.OpenApiV31IT.Config;
import org.citrusframework.spi.Resources;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;

import java.util.Locale;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * Client and server side tests with an OpenAPI 3.1 specification, using 3.1 specific features such as
 * type arrays ({@code type: [string, 'null']}), {@code const}, numeric {@code exclusiveMinimum},
 * schema {@code examples}, {@code $ref} with sibling keywords and {@code webhooks}.
 */
@CitrusSpringSupport
@ContextConfiguration(classes = {CitrusSpringConfig.class, Config.class})
@DirtiesContext
@Isolated("ITs share one HTTP server instance and bind an ephemeral TCP port that may collide with other parallel test classes")
public class OpenApiV31IT implements TestActionSupport {

    private static Locale originalLocale;

    @BeforeAll
    static void forceEnglishLocale() {
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    private static final String VALID_PET = """
        {
          "id": 1001,
          "name": "hasso",
          "nickname": null,
          "kind": "pet",
          "category": { "id": 1, "name": "dog" },
          "tags": null,
          "status": "available"
        }""";

    private static final OpenApiSpecification petstoreSpec = OpenApiSpecification.from(
        Resources.create("classpath:org/citrusframework/openapi/petstore/petstore-v31.yaml"));

    @Autowired
    private HttpServer httpServer;

    @Autowired
    private HttpClient httpClient;

    @CitrusTest
    @Test
    public void clientShouldSucceedOnValidResponse(@CitrusResource TestCaseRunner runner) {
        runner.variable("petId", "1001");

        runner.when(openapi(petstoreSpec)
            .client(httpClient)
            .send("getPetById")
            .message()
            .fork(true));

        runner.then(http().server(httpServer)
            .receive()
            .get("/pet/1001"));

        runner.then(http().server(httpServer)
            .send()
            .response(OK)
            .message()
            .body(VALID_PET)
            .contentType(APPLICATION_JSON_VALUE));

        runner.then(openapi(petstoreSpec)
            .client(httpClient)
            .receive("getPetById", OK.name())
            .schemaValidation(true));
    }

    @CitrusTest
    @Test
    public void clientShouldFailOnConstViolation(@CitrusResource TestCaseRunner runner) {
        clientShouldFailOnInvalidResponse(runner, VALID_PET.replace("\"kind\": \"pet\"", "\"kind\": \"dog\""),
            "must be the constant value");
    }

    @CitrusTest
    @Test
    public void clientShouldFailOnTypeArrayViolation(@CitrusResource TestCaseRunner runner) {
        clientShouldFailOnInvalidResponse(runner, VALID_PET.replace("\"nickname\": null", "\"nickname\": 42"),
            "integer found");
    }

    @CitrusTest
    @Test
    public void clientShouldFailOnExclusiveMinimumViolation(@CitrusResource TestCaseRunner runner) {
        clientShouldFailOnInvalidResponse(runner, VALID_PET.replace("\"id\": 1001", "\"id\": 0"),
            "must have an exclusive minimum value of 0");
    }

    private void clientShouldFailOnInvalidResponse(TestCaseRunner runner, String body, String expectedError) {
        runner.variable("petId", "1001");

        runner.when(openapi(petstoreSpec)
            .client(httpClient)
            .send("getPetById")
            .message()
            .fork(true));

        runner.then(http().server(httpServer)
            .receive()
            .get("/pet/1001"));

        runner.then(http().server(httpServer)
            .send()
            .response(OK)
            .message()
            .body(body)
            .contentType(APPLICATION_JSON_VALUE));

        TestActionBuilder<?> receiveBuilder = openapi(petstoreSpec)
            .client(httpClient)
            .receive("getPetById", OK.name())
            .schemaValidation(true);

        runner.then(assertException()
            .exception(ValidationException.class)
            .message("@contains('%s')@".formatted(expectedError))
            .when(receiveBuilder));
    }

    @CitrusTest
    @Test
    public void clientShouldSendGeneratedRequest(@CitrusResource TestCaseRunner runner) {
        runner.when(openapi(petstoreSpec)
            .client(httpClient)
            .send("addPet")
            .autoFill(AutoFillType.ALL)
            .message()
            .fork(true));

        runner.then(http().server(httpServer)
            .receive()
            .post("/pet")
            .message()
            .body("""
                {
                  "id": "@greaterThan(0)@",
                  "name": "@notEmpty()@",
                  "nickname": "@ignore@",
                  "kind": "pet",
                  "category": { "id": "@isNumber()@", "name": "@ignore@" },
                  "tags": "@ignore@",
                  "status": "@matches(available|pending|sold)@"
                }"""));

        runner.then(http().server(httpServer)
            .send()
            .response(CREATED)
            .message()
            .body(VALID_PET)
            .contentType(APPLICATION_JSON_VALUE));

        runner.then(openapi(petstoreSpec)
            .client(httpClient)
            .receive("addPet", CREATED.name())
            .schemaValidation(true));
    }

    @CitrusTest
    @Test
    public void serverShouldReceiveValidRequestAndSendGeneratedResponse(@CitrusResource TestCaseRunner runner) {
        runner.when(http()
            .client(httpClient)
            .send()
            .post("/pet")
            .message()
            .body(VALID_PET)
            .contentType(APPLICATION_JSON_VALUE)
            .fork(true));

        runner.then(openapi(petstoreSpec)
            .server(httpServer)
            .receive("addPet"));

        runner.then(openapi(petstoreSpec)
            .server(httpServer)
            .send("addPet", CREATED.name())
            .autoFill(AutoFillType.ALL));

        runner.then(http()
            .client(httpClient)
            .receive()
            .response(CREATED)
            .message()
            .body("""
                {
                  "id": "@greaterThan(0)@",
                  "name": "@notEmpty()@",
                  "nickname": "@ignore@",
                  "kind": "pet",
                  "category": { "id": "@isNumber()@", "name": "@ignore@" },
                  "tags": "@ignore@",
                  "status": "@matches(available|pending|sold)@"
                }"""));
    }

    @CitrusTest
    @Test
    public void serverShouldFailOnInvalidRequest(@CitrusResource TestCaseRunner runner) {
        runner.when(http()
            .client(httpClient)
            .send()
            .post("/pet")
            .message()
            .body(VALID_PET.replace("\"kind\": \"pet\"", "\"kind\": \"dog\""))
            .contentType(APPLICATION_JSON_VALUE)
            .fork(true));

        TestActionBuilder<?> receiveBuilder = openapi(petstoreSpec)
            .server(httpServer)
            .receive("addPet");

        runner.then(assertException()
            .exception(ValidationException.class)
            .message("@contains('must be the constant value')@")
            .when(receiveBuilder));

        runner.then(http()
            .server(httpServer)
            .send()
            .response(HttpStatus.BAD_REQUEST));

        runner.then(http()
            .client(httpClient)
            .receive()
            .response(HttpStatus.BAD_REQUEST));
    }

    @Configuration
    public static class Config {

        @Bean
        public HttpServer httpServer() {
            return new HttpServerBuilder()
                .port(0)
                .timeout(5000L)
                .autoStart(true)
                .defaultStatus(HttpStatus.NO_CONTENT)
                .build();
        }

        @Bean
        public HttpClient httpClient(HttpServer httpServer) {
            httpServer.initialize();

            return new HttpClientBuilder()
                .requestUrl("http://localhost:%d".formatted(httpServer.getPort()))
                .build();
        }
    }
}
