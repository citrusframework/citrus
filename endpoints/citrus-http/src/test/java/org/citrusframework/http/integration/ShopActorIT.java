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

package org.citrusframework.http.integration;

import org.citrusframework.GherkinTestActionRunner;
import org.citrusframework.TestActionRunner;
import org.citrusframework.TestBehavior;
import org.citrusframework.annotations.CitrusEndpoint;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.api.actions.http.HttpClientActionBuilder;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.dsl.http.HttpTestActionSupport;
import org.citrusframework.http.client.HttpClient;
import org.citrusframework.http.client.HttpClientBuilder;
import org.citrusframework.http.config.annotation.HttpServerConfig;
import org.citrusframework.http.server.HttpServer;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ContextConfiguration;

@CitrusSpringSupport
@ContextConfiguration(classes = CitrusSpringConfig.class)
public class ShopActorIT implements TestActionSupport {

    @CitrusEndpoint(name = "aliceShopServer")
    @HttpServerConfig(port = 0, autoStart = true)
    private HttpServer aliceShopServer;

    @CitrusEndpoint(name = "bobShopServer")
    @HttpServerConfig(port = 0, autoStart = true)
    private HttpServer bobShopServer;

    @Test
    @CitrusTest
    public void shoppersPlaceOrdersInParallel(@CitrusResource GherkinTestActionRunner runner) {
        Shopper alice = new Shopper("alice", CanCallShop.at("alice", "http://localhost:" + aliceShopServer.getPort()));
        Shopper bob = new Shopper("bob", CanCallShop.at("bob", "http://localhost:" + bobShopServer.getPort()));

        runner.given(doFinally().actions(
                stop(aliceShopServer),
                stop(bobShopServer)));

        runner.when(parallel().actions(
                apply(alice.placesAnOrder("SKU-1", 2)),
                apply(bob.placesAnOrder("SKU-2", 1)),
                sequential().actions(
                        http().server(aliceShopServer)
                                .receive()
                                .post("/orders/alice")
                                .message()
                                .body("SKU-1 x 2"),
                        http().server(aliceShopServer)
                                .send()
                                .response(HttpStatus.CREATED.value())
                                .message()
                                .contentType("text/plain")
                                .body("accepted"),
                        http().server(bobShopServer)
                                .receive()
                                .post("/orders/bob")
                                .message()
                                .body("SKU-2 x 1"),
                        http().server(bobShopServer)
                                .send()
                                .response(HttpStatus.CREATED.value())
                                .message()
                                .contentType("text/plain")
                                .body("accepted"))));

        runner.then(parallel().actions(
                apply(alice.seesOrderAccepted()),
                apply(bob.seesOrderAccepted())));
    }

    record Shopper(String name, CanCallShop shop) {

        TestBehavior placesAnOrder(String sku, int qty) {
            return new PlacesAnOrder(name, shop, sku, qty);
        }

        TestBehavior seesOrderAccepted() {
            return new ConfirmOrderAccepted(name, shop);
        }
    }

    record PlacesAnOrder(String actor, CanCallShop shop, String sku, int qty) implements TestBehavior {

        @Override
        public String getName() {
            return actor + " places an order";
        }

        @Override
        public void apply(TestActionRunner runner) {
            runner.run(shop.shop()
                    .send()
                    .post("/orders/" + actor)
                    .message()
                    .contentType("text/plain")
                    .body("%s x %d".formatted(sku, qty)));
        }
    }

    record ConfirmOrderAccepted(String actor, CanCallShop shop) implements TestBehavior {

        @Override
        public String getName() {
            return actor + " sees order accepted";
        }

        @Override
        public void apply(TestActionRunner runner) {
            runner.run(shop.shop()
                    .receive()
                    .response(HttpStatus.CREATED)
                    .message()
                    .body("accepted"));
        }
    }

    static final class CanCallShop implements HttpTestActionSupport {

        private final HttpClient client;

        private CanCallShop(HttpClient client) {
            this.client = client;
        }

        static CanCallShop at(String actor, String baseUrl) {
            HttpClientBuilder builder = new HttpClientBuilder();
            builder.name(actor + "Client");
            return new CanCallShop(builder
                    .requestUrl(baseUrl)
                    .build());
        }

        HttpClientActionBuilder<?, ?> shop() {
            return http().client(client);
        }
    }
}
