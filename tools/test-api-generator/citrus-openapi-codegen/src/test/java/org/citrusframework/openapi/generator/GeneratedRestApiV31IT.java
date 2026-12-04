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

package org.citrusframework.openapi.generator;

import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.api.openapi.AutoFillType;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.http.client.HttpClient;
import org.citrusframework.http.client.HttpClientBuilder;
import org.citrusframework.http.server.HttpServer;
import org.citrusframework.http.server.HttpServerBuilder;
import org.citrusframework.junit.jupiter.spring.CitrusSpringExtension;
import org.citrusframework.openapi.generator.rest.petstore31.request.PetApi;
import org.citrusframework.openapi.generator.rest.petstore31.spring.PetStore31BeanConfiguration;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.citrusframework.actions.PurgeEndpointAction.Builder.purgeEndpoints;
import static org.citrusframework.http.actions.HttpActionBuilder.http;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * Tests the API generated from an OpenAPI 3.1 specification, using 3.1 specific features such as type arrays,
 * {@code const}, numeric {@code exclusiveMinimum} and {@code webhooks}.
 */
@ExtendWith(CitrusSpringExtension.class)
@SpringBootTest(classes = {PetStore31BeanConfiguration.class, CitrusSpringConfig.class,
    GeneratedRestApiV31IT.Config.class})
class GeneratedRestApiV31IT {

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

    @Autowired
    private HttpServer petStore31Server;

    @Autowired
    private PetApi petApi;

    @Test
    @CitrusTest
    void shouldSendRequestAndValidateResponse(@CitrusResource TestCaseRunner runner) {
        runner.given(purgeEndpoints().endpoint("petStore31Server"));

        runner.when(petApi.sendGetPetById(1001L)
            .fork(true));

        runner.then(http().server(petStore31Server)
            .receive()
            .get("/api/v31/pet/1001"));

        runner.then(http().server(petStore31Server)
            .send()
            .response(OK)
            .message()
            .body(VALID_PET)
            .contentType(APPLICATION_JSON_VALUE));

        runner.then(petApi.receiveGetPetById(OK));
    }

    @Test
    @CitrusTest
    void shouldFailOnResponseViolatingOpenApi31Schema(@CitrusResource TestCaseRunner runner) {
        runner.given(purgeEndpoints().endpoint("petStore31Server"));

        runner.when(petApi.sendGetPetById(1001L)
            .fork(true));

        runner.then(http().server(petStore31Server)
            .receive()
            .get("/api/v31/pet/1001"));

        runner.then(http().server(petStore31Server)
            .send()
            .response(OK)
            .message()
            .body(VALID_PET.replace("\"nickname\": null", "\"nickname\": 42"))
            .contentType(APPLICATION_JSON_VALUE));

        assertThatThrownBy(() -> runner.then(petApi.receiveGetPetById(OK)))
            .isInstanceOf(TestCaseFailedException.class)
            .hasCauseInstanceOf(ValidationException.class)
            .hasMessageContaining("integer found, [string, null] expected");
    }

    @Test
    @CitrusTest
    void shouldSendGeneratedRequest(@CitrusResource TestCaseRunner runner) {
        runner.given(purgeEndpoints().endpoint("petStore31Server"));

        runner.when(petApi.sendAddPet()
            .autoFill(AutoFillType.ALL)
            .fork(true));

        runner.then(http().server(petStore31Server)
            .receive()
            .post("/api/v31/pet")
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

        runner.then(http().server(petStore31Server)
            .send()
            .response(CREATED)
            .message()
            .body(VALID_PET)
            .contentType(APPLICATION_JSON_VALUE));

        runner.then(petApi.receiveAddPet(CREATED));
    }

    @TestConfiguration
    public static class Config {

        @Bean
        public HttpServer petStore31Server() {
            return new HttpServerBuilder()
                .port(0)
                .timeout(5000L)
                .autoStart(true)
                .defaultStatus(NO_CONTENT)
                .build();
        }

        @Bean(name = "petstore31.endpoint")
        public HttpClient petStore31Client(@Qualifier("petStore31Server") HttpServer petStore31Server) {
            petStore31Server.initialize();
            return new HttpClientBuilder()
                .requestUrl("http://localhost:%d".formatted(petStore31Server.getPort()))
                .build();
        }
    }
}
