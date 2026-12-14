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

package org.citrusframework.camel.xml;

import java.nio.charset.StandardCharsets;

import org.apache.camel.CamelContext;
import org.citrusframework.TestCase;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.camel.actions.CamelControlBusAction;
import org.citrusframework.camel.actions.CreateCamelRouteAction;
import org.citrusframework.camel.actions.RemoveCamelRouteAction;
import org.citrusframework.camel.actions.StartCamelRouteAction;
import org.citrusframework.camel.actions.StopCamelRouteAction;
import org.citrusframework.camel.config.handler.CitrusCamelConfigNamespaceHandler;
import org.citrusframework.camel.config.handler.CitrusCamelTestcaseNamespaceHandler;
import org.citrusframework.camel.config.xml.CamelControlBusActionParser;
import org.citrusframework.camel.config.xml.CamelEndpointParser;
import org.citrusframework.camel.config.xml.CamelSyncEndpointParser;
import org.citrusframework.camel.config.xml.CreateCamelRouteActionParser;
import org.citrusframework.camel.config.xml.RemoveCamelRouteActionParser;
import org.citrusframework.camel.config.xml.StartCamelRouteActionParser;
import org.citrusframework.camel.config.xml.StopCamelRouteActionParser;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Migrates a legacy Camel Spring XML test with the namespace migration tool from #2219
 * and loads/executes the result with citrus-spring-xml.
 */
class SpringXmlCamelNamespaceMigrationTest {

    @Test
    void shouldLoadAndExecuteNamespaceMigratedCamelTest() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/camel/xml/LegacyCamelSpring.xml")
                .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("MIGRATION WARNING")
                .doesNotContain("<camel:")
                .contains("<camel")
                .contains("<create-routes")
                .contains("<start-routes")
                .contains("<stop-routes")
                .contains("<remove-routes")
                .contains("<control-bus")
                .contains("http://citrusframework.org/schema/xml/testcase")
                .contains("http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                .contains("camel-context=\"citrusCamelContext\"")
                .contains("id=\"route_1\"")
                .contains("id=\"route_2\"")
                .contains("<result>Stopped</result>")
                .contains("<result>Started</result>");
        assertThat(migrated.split("<control-bus", -1)).hasSize(3);

        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            CamelContext camelContext = applicationContext.getBean("citrusCamelContext", CamelContext.class);

            SequenceBeforeTest beforeTest = applicationContext.getBean("beforeTest", SequenceBeforeTest.class);
            assertThat(beforeTest.getActions()).singleElement().isInstanceOfSatisfying(CreateCamelRouteAction.class,
                    create -> {
                        assertThat(create.getName()).isEqualTo("camel:create-routes");
                        assertThat(create.getCamelContext()).isSameAs(camelContext);
                        assertThat(create.getRoutes()).extracting("id").containsExactly("route_1", "route_2");
                    });

            TestCase testCase = applicationContext.getBean("LegacyCamelSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).hasSize(6);
            assertThat(testCase.getActions().get(0)).isInstanceOfSatisfying(StopCamelRouteAction.class,
                    stop -> {
                        assertThat(stop.getName()).isEqualTo("camel:stop-routes");
                        assertThat(stop.getCamelContext()).isSameAs(camelContext);
                        assertThat(stop.getRouteIds()).containsExactly("route_1");
                    });
            assertThat(testCase.getActions().get(1)).isInstanceOfSatisfying(CamelControlBusAction.class,
                    controlBus -> {
                        assertThat(controlBus.getName()).isEqualTo("camel:controlbus");
                        assertThat(controlBus.getCamelContext()).isSameAs(camelContext);
                        assertThat(controlBus.getRouteId()).isEqualTo("route_1");
                        assertThat(controlBus.getAction()).isEqualTo("status");
                        assertThat(controlBus.getResult()).isEqualTo("Stopped");
                    });
            assertThat(testCase.getActions().get(2)).isInstanceOfSatisfying(StartCamelRouteAction.class,
                    start -> {
                        assertThat(start.getName()).isEqualTo("camel:start-routes");
                        assertThat(start.getCamelContext()).isSameAs(camelContext);
                        assertThat(start.getRouteIds()).containsExactly("route_1");
                    });
            assertThat(testCase.getActions().get(3)).isInstanceOfSatisfying(CamelControlBusAction.class,
                    controlBus -> {
                        assertThat(controlBus.getCamelContext()).isSameAs(camelContext);
                        assertThat(controlBus.getRouteId()).isEqualTo("route_1");
                        assertThat(controlBus.getAction()).isEqualTo("status");
                        assertThat(controlBus.getResult()).isEqualTo("Started");
                    });
            assertThat(testCase.getActions().get(4)).isInstanceOfSatisfying(StopCamelRouteAction.class,
                    stop -> {
                        assertThat(stop.getName()).isEqualTo("camel:stop-routes");
                        assertThat(stop.getCamelContext()).isSameAs(camelContext);
                        assertThat(stop.getRouteIds()).containsExactly("route_2");
                    });
            assertThat(testCase.getActions().get(5)).isInstanceOfSatisfying(RemoveCamelRouteAction.class,
                    remove -> {
                        assertThat(remove.getName()).isEqualTo("camel:remove-routes");
                        assertThat(remove.getCamelContext()).isSameAs(camelContext);
                        assertThat(remove.getRouteIds()).containsExactly("route_2");
                    });

            try {
                camelContext.start();

                TestContext context = new TestContext();
                context.setEndpointFactory(new DefaultEndpointFactory());
                context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));
                assertThatCode(() -> {
                    try {
                        beforeTest.getActions().get(0).execute(context);
                        assertThat(camelContext.getRoute("route_1")).isNotNull();
                        assertThat(camelContext.getRoute("route_2")).isNotNull();

                        testCase.execute(context);
                    } finally {
                        testCase.finish(context);
                    }
                }).doesNotThrowAnyException();

                assertThat(camelContext.getRoute("route_1")).isNotNull();
                assertThat(camelContext.getRoute("route_2")).isNull();
            } finally {
                camelContext.stop();
            }
        }
    }

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @ValueSource(classes = {
            CitrusCamelTestcaseNamespaceHandler.class,
            CreateCamelRouteActionParser.class,
            StartCamelRouteActionParser.class,
            StopCamelRouteActionParser.class,
            RemoveCamelRouteActionParser.class,
            CamelControlBusActionParser.class
    })
    void shouldMarkLegacyCamelSpringXmlTypeDeprecated(Class<?> type) {
        Deprecated deprecation = type.getAnnotation(Deprecated.class);
        assertThat(deprecation).isNotNull();
        assertThat(deprecation.since()).isEqualTo("5.3.0");
    }

    @ParameterizedTest
    @ValueSource(classes = {
            CitrusCamelConfigNamespaceHandler.class,
            CamelEndpointParser.class,
            CamelSyncEndpointParser.class
    })
    void shouldRetainSharedCamelSpringXmlType(Class<?> type) {
        assertThat(type.isAnnotationPresent(Deprecated.class)).isFalse();
    }
}
