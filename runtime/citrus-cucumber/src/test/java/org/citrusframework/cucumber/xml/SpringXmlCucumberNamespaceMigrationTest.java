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

package org.citrusframework.cucumber.xml;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.citrusframework.actions.EchoAction;
import org.citrusframework.context.TestContext;
import org.citrusframework.log.DefaultLogModifier;
import org.citrusframework.cucumber.config.handler.CucumberTestcaseNamespaceHandler;
import org.citrusframework.cucumber.config.xml.StepTemplateParser;
import org.citrusframework.cucumber.container.StepTemplate;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Migrates a legacy Cucumber Spring XML steps file with the namespace migration tool from #2219
 * and loads the result with citrus-spring-xml. Step definitions stay top level step beans in the
 * migrated Spring bean file, so CitrusSpringBackend keeps finding StepTemplate beans when it loads
 * the file from a Spring application context. Cucumber glue execution itself stays covered by the
 * existing Cucumber integration tests.
 */
class SpringXmlCucumberNamespaceMigrationTest {

    @Test
    void shouldLoadNamespaceMigratedCucumberSteps() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/cucumber/xml/LegacyCucumberSpring.xml")
                .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("MIGRATION WARNING")
                .doesNotContain("http://www.citrusframework.org/schema/cucumber/testcase")
                .doesNotContain("http://www.citrusframework.org/schema/testcase")
                .contains("step given=\"^My name is (.*)$\"")
                .contains("parameter-names=\"username\"")
                .contains("global-context=\"false\"")
                .contains("step when=\"^I say hello.*$\"")
                .contains(">Introduce the user</citrus:description>")
                .contains(">Check response</citrus:description>")
                .contains("http://citrusframework.org/schema/xml/testcase")
                .contains("http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd");
        assertThat(migrated.split("<citrus:step", -1)).hasSize(4);

        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            List<StepTemplate> steps = List.copyOf(applicationContext.getBeansOfType(StepTemplate.class).values());

            assertThat(steps).hasSize(3);

            assertThat(steps.get(0).getName()).isEqualTo("step(given)");
            assertThat(steps.get(0).getPattern().toString()).isEqualTo("^My name is (.*)$");
            assertThat(steps.get(0).getParameterNames()).containsExactly("username");
            assertThat(steps.get(0).isGlobalContext()).isFalse();
            assertThat(steps.get(0).getDescription()).isEqualTo("Introduce the user");
            assertThat(steps.get(0).getActions()).singleElement().isInstanceOfSatisfying(EchoAction.class,
                    echo -> assertThat(echo.getMessage()).isEqualTo("Hello ${username}!"));

            assertThat(steps.get(1).getName()).isEqualTo("step(when)");
            assertThat(steps.get(1).getPattern().toString()).isEqualTo("^I say hello.*$");
            assertThat(steps.get(1).getParameterNames()).isEmpty();
            assertThat(steps.get(1).isGlobalContext()).isTrue();
            assertThat(steps.get(1).getActions()).singleElement().isInstanceOfSatisfying(EchoAction.class,
                    echo -> assertThat(echo.getMessage()).isEqualTo("Hello!"));

            assertThat(steps.get(2).getName()).isEqualTo("step(then)");
            assertThat(steps.get(2).getPattern().toString()).isEqualTo("^the service should return: \"([^\"]*)\"$");
            assertThat(steps.get(2).getParameterNames()).containsExactly("body");
            assertThat(steps.get(2).getDescription()).isEqualTo("Check response");
            assertThat(steps.get(2).getActions()).singleElement().isInstanceOfSatisfying(EchoAction.class,
                    echo -> assertThat(echo.getMessage()).isEqualTo("You just said: ${body}"));

            TestContext context = new TestContext();
            context.setLogModifier(new DefaultLogModifier());
            assertThatCode(() -> steps.get(1).execute(context)).doesNotThrowAnyException();
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldMarkLegacyCucumberSpringXmlParsersDeprecated() {
        String since = "5.3.0";

        Deprecated handlerDeprecated = CucumberTestcaseNamespaceHandler.class.getAnnotation(Deprecated.class);
        assertThat(handlerDeprecated).isNotNull();
        assertThat(handlerDeprecated.since()).isEqualTo(since);

        Deprecated parserDeprecated = StepTemplateParser.class.getAnnotation(Deprecated.class);
        assertThat(parserDeprecated).isNotNull();
        assertThat(parserDeprecated.since()).isEqualTo(since);

        assertThat(StepTemplate.class.getAnnotation(Deprecated.class)).isNull();
    }
}
