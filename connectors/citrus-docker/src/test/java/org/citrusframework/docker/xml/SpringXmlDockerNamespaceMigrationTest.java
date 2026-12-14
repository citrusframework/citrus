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

package org.citrusframework.docker.xml;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.docker.actions.DockerExecuteAction;
import org.citrusframework.docker.client.DockerClient;
import org.citrusframework.docker.command.ContainerCreate;
import org.citrusframework.docker.command.ContainerInspect;
import org.citrusframework.docker.command.ContainerRemove;
import org.citrusframework.docker.command.ContainerStart;
import org.citrusframework.docker.command.ContainerStop;
import org.citrusframework.docker.command.ContainerWait;
import org.citrusframework.docker.command.ImageBuild;
import org.citrusframework.docker.command.ImageInspect;
import org.citrusframework.docker.command.ImagePull;
import org.citrusframework.docker.command.ImageRemove;
import org.citrusframework.docker.config.handler.CitrusDockerConfigNamespaceHandler;
import org.citrusframework.docker.config.handler.CitrusDockerTestcaseNamespaceHandler;
import org.citrusframework.docker.config.xml.DockerClientParser;
import org.citrusframework.docker.config.xml.DockerExecuteActionParser;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrates a legacy Docker Spring XML test with the namespace migration tool from #2219
 * and loads the result with citrus-spring-xml. Execution needs a reachable Docker daemon,
 * so this test verifies the migrated test case loading and the wiring/state of the built actions instead.
 *
 * The fixture covers all elements of the Docker test case namespace: info, ping, version, build, pull,
 * inspect for image and container, remove for image and container, start, stop, wait and create.
 */
class SpringXmlDockerNamespaceMigrationTest {

    @Test
    void shouldLoadNamespaceMigratedDockerTest() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/docker/xml/LegacyDockerSpring.xml")
            .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("<docker:");
        assertThat(countOccurrences(migrated, "<docker")).isEqualTo(13);
        assertThat(countOccurrences(migrated, "client=\"dockerClient\"")).isEqualTo(13);
        assertThat(countOccurrences(migrated, "<inspect ")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<inspect-image")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<remove ")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<remove-image")).isEqualTo(1);
        assertThat(migrated)
            .contains("http://citrusframework.org/schema/xml/testcase")
            .contains("<description>Show Docker system information</description>")
            .contains("result=\"{&quot;containers&quot;: 3}\"")
            .contains("<info")
            .contains("<ping")
            .contains("<version")
            .contains("<build-image")
            .contains("<pull-image")
            .contains("<inspect-image")
            .contains("<inspect")
            .contains("<remove-image")
            .contains("<remove")
            .contains("<start")
            .contains("<stop")
            .contains("<wait")
            .contains("<create")
            .contains("docker-file=\"path_to_dockerfile\"")
            .contains("binds=\"/opt/data:/data:ro\"")
            .contains("image=\"image_pull\"")
            .contains("container=\"container_start\"");

        try (GenericXmlApplicationContext applicationContext = new GenericXmlApplicationContext(
                new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            DockerClient dockerClient = applicationContext.getBean("dockerClient", DockerClient.class);

            TestCase testCase = applicationContext.getBean("LegacyDockerSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).hasSize(13);

            DockerExecuteAction info = assertAction(testCase.getActions().get(0));
            assertThat(info.getDockerClient()).isSameAs(dockerClient);
            assertThat(info.getDescription()).isEqualTo("Show Docker system information");
            assertThat(info.getCommand()).isInstanceOf(org.citrusframework.docker.command.Info.class);
            assertThat(info.getCommand().getParameters()).isEmpty();
            assertThat(info.getExpectedCommandResult()).isEqualTo("{\"containers\": 3}");

            DockerExecuteAction ping = assertAction(testCase.getActions().get(1));
            assertThat(ping.getDockerClient()).isSameAs(dockerClient);
            assertThat(ping.getCommand()).isInstanceOf(org.citrusframework.docker.command.Ping.class);
            assertThat(ping.getCommand().getParameters()).isEmpty();

            DockerExecuteAction version = assertAction(testCase.getActions().get(2));
            assertThat(version.getDockerClient()).isSameAs(dockerClient);
            assertThat(version.getCommand()).isInstanceOf(org.citrusframework.docker.command.Version.class);
            assertThat(version.getCommand().getParameters()).isEmpty();

            DockerExecuteAction build = assertAction(testCase.getActions().get(3));
            assertThat(build.getDockerClient()).isSameAs(dockerClient);
            assertThat(build.getCommand()).isInstanceOf(ImageBuild.class);
            assertThat(build.getCommand().getParameters())
                .containsEntry("tag", "image_tag")
                .containsEntry("basedir", "base_dir")
                .containsEntry("dockerfile", "path_to_dockerfile")
                .containsEntry("no-cache", Boolean.TRUE)
                .containsEntry("quiet", Boolean.TRUE)
                .containsEntry("remove", Boolean.FALSE);

            DockerExecuteAction pull = assertAction(testCase.getActions().get(4));
            assertThat(pull.getDockerClient()).isSameAs(dockerClient);
            assertThat(pull.getCommand()).isInstanceOf(ImagePull.class);
            assertThat(pull.getCommand().getParameters())
                .containsEntry("image", "image_pull")
                .containsEntry("tag", "image_tag")
                .containsEntry("registry", "docker_registry")
                .containsEntry("repository", "docker_repository");

            DockerExecuteAction inspectImage = assertAction(testCase.getActions().get(5));
            assertThat(inspectImage.getDockerClient()).isSameAs(dockerClient);
            assertThat(inspectImage.getCommand()).isInstanceOf(ImageInspect.class);
            assertThat(inspectImage.getCommand().getParameters())
                .containsEntry("image", "image_inspect");

            DockerExecuteAction inspectContainer = assertAction(testCase.getActions().get(6));
            assertThat(inspectContainer.getDockerClient()).isSameAs(dockerClient);
            assertThat(inspectContainer.getCommand()).isInstanceOf(ContainerInspect.class);
            assertThat(inspectContainer.getCommand().getParameters())
                .containsEntry("container", "container_inspect");

            DockerExecuteAction removeImage = assertAction(testCase.getActions().get(7));
            assertThat(removeImage.getDockerClient()).isSameAs(dockerClient);
            assertThat(removeImage.getCommand()).isInstanceOf(ImageRemove.class);
            assertThat(removeImage.getCommand().getParameters())
                .containsEntry("image", "image_remove")
                .containsEntry("force", Boolean.TRUE);

            DockerExecuteAction removeContainer = assertAction(testCase.getActions().get(8));
            assertThat(removeContainer.getDockerClient()).isSameAs(dockerClient);
            assertThat(removeContainer.getCommand()).isInstanceOf(ContainerRemove.class);
            assertThat(removeContainer.getCommand().getParameters())
                .containsEntry("container", "container_remove")
                .containsEntry("force", Boolean.TRUE);

            DockerExecuteAction start = assertAction(testCase.getActions().get(9));
            assertThat(start.getDockerClient()).isSameAs(dockerClient);
            assertThat(start.getCommand()).isInstanceOf(ContainerStart.class);
            assertThat(start.getCommand().getParameters())
                .containsEntry("container", "container_start");

            DockerExecuteAction stop = assertAction(testCase.getActions().get(10));
            assertThat(stop.getDockerClient()).isSameAs(dockerClient);
            assertThat(stop.getCommand()).isInstanceOf(ContainerStop.class);
            assertThat(stop.getCommand().getParameters())
                .containsEntry("container", "container_stop");

            DockerExecuteAction create = assertAction(testCase.getActions().get(11));
            assertThat(create.getDockerClient()).isSameAs(dockerClient);
            assertThat(create.getCommand()).isInstanceOf(ContainerCreate.class);
            assertThat(create.getCommand().getParameters())
                .containsEntry("image", "image_create")
                .containsEntry("name", "foo_container")
                .containsEntry("cmd", "echo 'Hello World'")
                .containsEntry("hostname", "foo_host")
                .containsEntry("domain-name", "domain_name")
                .containsEntry("entrypoint", "bash")
                .containsEntry("working-dir", ".")
                .containsEntry("attach-stderr", Boolean.FALSE)
                .containsEntry("attach-stdin", Boolean.FALSE)
                .containsEntry("attach-stdout", Boolean.TRUE)
                .containsEntry("capability-add", "CHOWN,KILL")
                .containsEntry("capability-drop", "NET_ADMIN,SYS_BOOT")
                .containsEntry("env", "-Dsource.encoding=UTF-8")
                .containsEntry("exposed-ports", "tcp:8080")
                .containsEntry("port-specs", "8080;8088")
                .containsEntry("port-bindings", "8088:8080")
                .containsEntry("volumes", "path/to/volume")
                .containsEntry("binds", "/opt/data:/data:ro");

            DockerExecuteAction wait = assertAction(testCase.getActions().get(12));
            assertThat(wait.getDockerClient()).isSameAs(dockerClient);
            assertThat(wait.getCommand()).isInstanceOf(ContainerWait.class);
            assertThat(wait.getCommand().getParameters())
                .containsEntry("container", "container_wait");
        }
    }

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @ValueSource(classes = {CitrusDockerTestcaseNamespaceHandler.class, DockerExecuteActionParser.class})
    void shouldMarkLegacyDockerSpringXmlTypeDeprecated(Class<?> type) {
        Deprecated deprecation = type.getAnnotation(Deprecated.class);
        assertThat(deprecation).isNotNull();
        assertThat(deprecation.since()).isEqualTo("5.3.0");
    }

    @ParameterizedTest
    @ValueSource(classes = {CitrusDockerConfigNamespaceHandler.class, DockerClientParser.class})
    void shouldRetainSharedDockerSpringXmlType(Class<?> type) {
        assertThat(type.isAnnotationPresent(Deprecated.class)).isFalse();
    }

    private static DockerExecuteAction assertAction(TestAction action) {
        assertThat(action).isInstanceOf(DockerExecuteAction.class);
        assertThat(action.getName()).isEqualTo("docker-execute");
        return (DockerExecuteAction) action;
    }

    private static int countOccurrences(String text, String token) {
        return text.split(Pattern.quote(token), -1).length - 1;
    }
}
