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

package org.citrusframework.xml.migration;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import java.nio.file.Path;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

/**
 * @author Christoph Deppisch
 */
public class SpringXmlNamespaceMigrationTest {

    private static final String SOURCE_PATH = "org/citrusframework/xml/migration/spring-namespace/";

    private final SpringXmlTestMigration migration = new SpringXmlTestMigration();

    @Test
    void shouldMigrateNamespaceAndKeepSpringBeans() throws Exception {
        String migrated = migration.migrateTest(fixture("NamespaceIT.xml"), SpringXmlTestMigration.Mode.NAMESPACE);

        Assertions.assertThat(migrated).contains("<spring:beans")
                .contains("xmlns=\"http://citrusframework.org/schema/xml/testcase\"")
                .contains("xmlns:spring=\"http://www.springframework.org/schema/beans\"")
                .contains("http://citrusframework.org/schema/xml/testcase http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                // the XSLT processor sorts attributes of the result by name
                .contains("<spring:bean")
                .contains("id=\"helloBean\"")
                .contains("class=\"java.lang.String\"")
                .contains("<citrus:direct-endpoint id=\"helloEndpoint\" queue=\"helloQueue\"/>")
                .contains("<citrus:before-test id=\"beforeTest\">")
                .contains("<sleep seconds=\"1\"/>")
                .contains("<echo>")
                .contains("<message>Before</message>")
                // the XSLT processor sorts attributes of the result by name
                .contains("<test")
                .contains("name=\"NamespaceIT\"")
                .contains("author=\"Christoph\"")
                .contains("status=\"FINAL\"")
                .contains("<apply-template name=\"greet\"/>")
                .contains("<template")
                .contains("name=\"greet\"")
                .contains("global-context=\"true\"")
                .doesNotContain("http://www.citrusframework.org/schema/testcase")
                .doesNotContain("ns0:")
                .doesNotContain("<meta-info>")
                .doesNotContain("<call-template");
        Assertions.assertThat(SpringXmlTestMigration.getWarnings(migrated))
                .noneMatch(warning -> warning.contains("separate template file"));
    }

    @Test
    void shouldKeepSpringBeanContentWithoutBlankLines() throws Exception {
        String migrated = migration.migrateTest(fixture("NamespaceIT.xml"), SpringXmlTestMigration.Mode.NAMESPACE);

        List<String> lines = List.of(migrated.split(System.lineSeparator()));
        int root = lines.indexOf(lines.stream().filter(line -> line.contains("<spring:beans")).findFirst().orElseThrow());
        Assertions.assertThat(lines.subList(root, lines.size())).map(String::isBlank).doesNotContain(true);
    }

    @Test
    void shouldMigratePrefixedNamespaceAndAppendMissingSchemaLocation() throws Exception {
        String migrated = migration.migrateTest(fixture("NamespacePrefixedIT.xml"), SpringXmlTestMigration.Mode.NAMESPACE);

        Assertions.assertThat(migrated).contains("<beans")
                .contains("xmlns=\"http://www.springframework.org/schema/beans\"")
                .contains("xmlns:ct=\"http://citrusframework.org/schema/xml/testcase\"")
                .contains("http://citrusframework.org/schema/xml/testcase http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                .contains("<ct:test name=\"NamespacePrefixedIT\">")
                .doesNotContain("http://www.citrusframework.org/schema/testcase");
    }

    @Test
    void shouldKeepFullMigrationAsDefault() throws Exception {
        String source = fixture("NamespaceIT.xml");

        Assertions.assertThat(migration.migrateTest(source, SpringXmlTestMigration.Mode.FULL))
                .isEqualTo(migration.migrateTest(source));
        Assertions.assertThat(migration.migrateTest(source, SpringXmlTestMigration.Mode.FULL)).doesNotContain("spring:beans");
    }

    @Test
    void shouldParseModeNames() {
        Assertions.assertThat(SpringXmlTestMigration.Mode.from("full")).isEqualTo(SpringXmlTestMigration.Mode.FULL);
        Assertions.assertThat(SpringXmlTestMigration.Mode.from("NAMESPACE")).isEqualTo(SpringXmlTestMigration.Mode.NAMESPACE);

        Assertions.assertThatThrownBy(() -> SpringXmlTestMigration.Mode.from("partial"))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Unknown migration mode 'partial' (expected 'full' or 'namespace')");
        Assertions.assertThatThrownBy(() -> SpringXmlTestMigration.Mode.from(null))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Unknown migration mode 'null' (expected 'full' or 'namespace')");
    }

    @Test
    void shouldRejectMissingOrUnknownCliArguments() {
        Assertions.assertThat(SpringXmlTestMigration.cliMode(null)).isNull();
        Assertions.assertThat(SpringXmlTestMigration.cliMode(new String[0])).isNull();
        Assertions.assertThat(SpringXmlTestMigration.cliMode(new String[]{"a", "b", "full", "extra"})).isNull();
        Assertions.assertThat(SpringXmlTestMigration.cliMode(new String[]{"a", "b"})).isEqualTo(SpringXmlTestMigration.Mode.FULL);
        Assertions.assertThat(SpringXmlTestMigration.cliMode(new String[]{"a", "b", "namespace"})).isEqualTo(SpringXmlTestMigration.Mode.NAMESPACE);

        Assertions.assertThatThrownBy(() -> SpringXmlTestMigration.cliMode(new String[]{"a", "b", "partial"}))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Unknown migration mode 'partial' (expected 'full' or 'namespace')");
    }

    @Test
    void shouldMigrateDirectoryWithOneFilePerSource(@TempDir Path tempDir) throws Exception {
        Path sourceDirectory = Path.of(getClass().getResource("/org/citrusframework/xml/migration/spring-namespace/nested").toURI());

        SpringXmlTestMigration.MigrationResult result = migration.migrate(sourceDirectory, tempDir.resolve("target"), SpringXmlTestMigration.Mode.NAMESPACE);

        Assertions.assertThat(result.skipped()).containsExactly(sourceDirectory.resolve("MigratedIT.xml"));
        Assertions.assertThat(result.failed()).isEmpty();
        Assertions.assertThat(result.migrated()).extracting(SpringXmlTestMigration.MigratedFile::target)
                .containsExactly(tempDir.resolve("target/TemplatesOnlyIT.xml"));
        Assertions.assertThat(Files.readString(tempDir.resolve("target/TemplatesOnlyIT.xml")))
                .contains("<spring:beans")
                .contains("<template")
                .contains("name=\"sayHello\"")
                .contains("<echo>")
                .contains("<message>Hello</message>")
                .doesNotContain("http://www.citrusframework.org/schema/testcase");
    }

    @Test
    void shouldKeepSchemaLocationsOfOtherNamespaces() throws Exception {
        Assertions.assertThat(migration.migrateTest(fixture("NamespaceIT.xml"), SpringXmlTestMigration.Mode.NAMESPACE))
                .contains("http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd")
                .contains("http://citrusframework.org/schema/xml/testcase http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                .doesNotContain("http://citrusframework.org/schema/testcase ");
    }

    @Test
    void shouldKeepElementsOfTheDefaultSpringNamespaceUnprefixed() throws Exception {
        Assertions.assertThat(migration.migrateTest(fixture("NamespaceDefaultSpringIT.xml"), SpringXmlTestMigration.Mode.NAMESPACE))
                .contains("<beans xmlns=\"http://www.springframework.org/schema/beans\"")
                .contains("<bean class=\"java.lang.String\" id=\"helloBean\">")
                .contains("<constructor-arg value=\"Hello\"/>")
                .contains("<ct:test name=\"NamespaceDefaultSpringIT\">")
                .doesNotContain("xmlns:ns");
    }

    @Test
    void shouldNotCopyModuleActionsInLifecycleHooksSilently() throws Exception {
        String migrated = migration.migrateTest(fixture("NamespaceModuleActionsIT.xml"), SpringXmlTestMigration.Mode.NAMESPACE);

        Assertions.assertThat(migrated).contains("<citrus:before-test id=\"beforeTest\">");
        // The JDK XSLT processor selects the imported module templates only for some input layouts.
        // A module action must be converted or carry a warning. It is never copied without either.
        if (migrated.contains("<http:")) {
            Assertions.assertThat(migrated).contains("MIGRATION WARNING");
            String[] sections = migrated.split("<http:");
            int depth = 0;
            for (int i = 1; i < sections.length; i++) {
                String before = sections[i - 1];
                depth -= countOccurrences(before, "</http:");
                if (depth == 0) {
                    Assertions.assertThat(before.trim())
                            .as("warning comment before module element")
                            .endsWith("-->");
                }
                depth++;
            }
        } else {
            Assertions.assertThat(migrated)
                    .contains("<http client=\"httpClient\">")
                    .contains("<send-request>")
                    .contains("<POST>")
                    .doesNotContain("MIGRATION WARNING");
        }
    }

    private static int countOccurrences(String text, String part) {
        int count = 0;
        for (int index = text.indexOf(part); index >= 0; index = text.indexOf(part, index + part.length())) {
            count++;
        }
        return count;
    }

    private static String fixture(String name) throws Exception {
        return FileUtils.readToString(Resources.create(SOURCE_PATH + name), StandardCharsets.UTF_8);
    }
}
