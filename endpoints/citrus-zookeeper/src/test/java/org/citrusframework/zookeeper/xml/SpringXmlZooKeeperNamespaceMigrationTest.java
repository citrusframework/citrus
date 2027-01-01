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

package org.citrusframework.zookeeper.xml;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.zookeeper.server.NIOServerCnxnFactory;
import org.apache.zookeeper.server.ZooKeeperServer;
import org.apache.zookeeper.server.persistence.FileTxnSnapLog;
import org.citrusframework.TestCase;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.context.TestContext;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.citrusframework.zookeeper.actions.ZooExecuteAction;
import org.citrusframework.zookeeper.client.ZooClient;
import org.citrusframework.zookeeper.command.ZooResponse;
import org.citrusframework.zookeeper.config.handler.CitrusZooConfigNamespaceHandler;
import org.citrusframework.zookeeper.config.handler.CitrusZooTestcaseNamespaceHandler;
import org.citrusframework.zookeeper.config.xml.ZooClientParser;
import org.citrusframework.zookeeper.config.xml.ZooExecuteActionParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Migrates a legacy ZooKeeper Spring XML test with the namespace migration tool from #2219
 * and loads/executes the result with citrus-spring-xml against an embedded ZooKeeper server.
 */
class SpringXmlZooKeeperNamespaceMigrationTest {

    @TempDir
    private File dataDir;

    @Test
    void shouldLoadAndExecuteNamespaceMigratedZooKeeperTest() throws Exception {
        System.setProperty(FileTxnSnapLog.ZOOKEEPER_SNAPSHOT_TRUST_EMPTY, Boolean.TRUE.toString());

        ZooKeeperServer server = new ZooKeeperServer(dataDir, dataDir, 2000);
        NIOServerCnxnFactory serverFactory = new NIOServerCnxnFactory();
        serverFactory.configure(new InetSocketAddress("127.0.0.1", 0), 5000);
        serverFactory.startup(server);

        try {
            int port = serverFactory.getLocalPort();
            awaitPort(port);

            String legacy = new ClassPathResource("org/citrusframework/zookeeper/xml/LegacyZooKeeperSpring.xml")
                    .getContentAsString(StandardCharsets.UTF_8)
                    .replace("__EPHEMERAL_PORT__", String.valueOf(port));

            String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

            assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
            assertThat(migrated.split("<zookeeper", -1)).hasSize(10);
            assertThat(migrated).doesNotContain("<zookeeper:")
                    .contains("<info")
                    .contains("<create")
                    .contains("<delete")
                    .contains("<exists")
                    .contains("<get")
                    .contains("<set")
                    .contains("<children")
                    .contains("http://citrusframework.org/schema/xml/testcase")
                    .contains("http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                    .contains("client=\"zookeeperClient\"")
                    .contains("path=\"/legacy-zoo\"")
                    .contains("path=\"/legacy-zoo/child1\"")
                    .contains("data=\"some-data\"")
                    .contains("data=\"new-data\"")
                    .contains("mode=\"PERSISTENT\"")
                    .contains("acl=\"OPEN_ACL_UNSAFE\"")
                    .contains("&quot;path&quot;:&quot;/legacy-zoo&quot;")
                    .contains("path=\"$.responseData.state\"")
                    .contains("value=\"CONNECTED\"")
                    .contains("path=\"$.responseData.sessionId\"")
                    .contains("variable=\"sessionId\"");
            assertThat(migrated.split("client=\"zookeeperClient\"", -1)).hasSize(10);

            try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
                ZooClient zooClient = applicationContext.getBean("zookeeperClient", ZooClient.class);
                assertThat(zooClient.getZookeeperClientConfig().getUrl()).isEqualTo("127.0.0.1:" + port);

                TestCase testCase = applicationContext.getBean("LegacyZooKeeperSpringXmlTest", TestCase.class);
                assertThat(testCase.getActions()).hasSize(9);

                assertAction(testCase, 0, org.citrusframework.zookeeper.command.Info.class, zooClient);
                assertAction(testCase, 1, org.citrusframework.zookeeper.command.Create.class, zooClient);
                assertThat(((ZooExecuteAction) testCase.getActions().get(1)).getDescription()).isEqualTo("Create legacy node");
                assertThat(((ZooExecuteAction) testCase.getActions().get(1)).getExpectedCommandResult())
                        .isEqualTo("{\"responseData\":{\"path\":\"/legacy-zoo\"}}");
                assertThat(testCase.getActions().get(1).getName()).isEqualTo("zookeeper-execute");
                assertThat(((ZooExecuteAction) testCase.getActions().get(1)).getCommand().getParameters())
                        .containsEntry("path", "/legacy-zoo")
                        .containsEntry("data", "some-data")
                        .containsEntry("mode", "PERSISTENT")
                        .containsEntry("acl", "OPEN_ACL_UNSAFE");

                assertAction(testCase, 2, org.citrusframework.zookeeper.command.Exists.class, zooClient);
                assertAction(testCase, 3, org.citrusframework.zookeeper.command.GetData.class, zooClient);
                assertThat(((ZooExecuteAction) testCase.getActions().get(3)).getCommand().getParameters())
                        .containsEntry("path", "/legacy-zoo");

                ZooExecuteAction setAction = assertAction(testCase, 4, org.citrusframework.zookeeper.command.SetData.class, zooClient);
                assertThat(setAction.getCommand().getParameters())
                        .containsEntry("path", "/legacy-zoo")
                        .containsEntry("data", "new-data")
                        .containsEntry("version", 0);

                assertAction(testCase, 5, org.citrusframework.zookeeper.command.Create.class, zooClient);
                assertThat(((ZooExecuteAction) testCase.getActions().get(5)).getCommand().getParameters())
                        .containsEntry("path", "/legacy-zoo/child1");

                assertAction(testCase, 6, org.citrusframework.zookeeper.command.GetChildren.class, zooClient);

                ZooExecuteAction deleteChild = assertAction(testCase, 7, org.citrusframework.zookeeper.command.Delete.class, zooClient);
                assertThat(deleteChild.getCommand().getParameters())
                        .containsEntry("path", "/legacy-zoo/child1")
                        .containsEntry("version", 0);

                ZooExecuteAction deleteParent = assertAction(testCase, 8, org.citrusframework.zookeeper.command.Delete.class, zooClient);
                assertThat(deleteParent.getCommand().getParameters())
                        .containsEntry("path", "/legacy-zoo")
                        .containsEntry("version", 1);

                TestContext context = new TestContext();
                context.setEndpointFactory(new DefaultEndpointFactory());
                context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));

                try {
                    assertThatCode(() -> {
                        try {
                            testCase.execute(context);
                        } finally {
                            testCase.finish(context);
                        }
                    }).doesNotThrowAnyException();

                    ZooExecuteAction infoAction = (ZooExecuteAction) testCase.getActions().get(0);
                    assertThat(infoAction.getJsonPathMessageValidationContext().getJsonPathExpressions())
                            .containsEntry("$.responseData.state", "CONNECTED");
                    assertThat(infoAction.getCommand().getCommandResult())
                            .isInstanceOfSatisfying(ZooResponse.class, result -> {
                                assertThat(result.getResponseData()).containsEntry("state", "CONNECTED");
                                assertThat(context.getVariable("sessionId"))
                                        .isNotNull()
                                        .isEqualTo(String.valueOf(result.getResponseData().get("sessionId")));
                            });
                    assertThat(((ZooExecuteAction) testCase.getActions().get(1)).getCommand().getCommandResult())
                            .isInstanceOfSatisfying(ZooResponse.class, result -> assertThat(result.getResponseData())
                                    .containsEntry("path", "/legacy-zoo"));
                    assertThat(((ZooExecuteAction) testCase.getActions().get(3)).getCommand().getCommandResult())
                            .isInstanceOfSatisfying(ZooResponse.class, result -> assertThat(result.getResponseData())
                                    .containsEntry("data", "some-data"));
                    assertThat(((ZooExecuteAction) testCase.getActions().get(6)).getCommand().getCommandResult())
                            .isInstanceOfSatisfying(ZooResponse.class, result -> assertThat(result.getResponseData())
                                    .containsEntry("children", List.of("child1")));

                    assertThat(zooClient.getZooKeeperClient().exists("/legacy-zoo", false)).isNull();
                    assertThat(zooClient.getZooKeeperClient().exists("/legacy-zoo/child1", false)).isNull();
                } finally {
                    zooClient.getZooKeeperClient().close();
                }
            }
        } finally {
            try {
                serverFactory.shutdown();
            } finally {
                try {
                    server.shutdown();
                } finally {
                    server.getTxnLogFactory().close();
                }
            }
        }
    }

    private ZooExecuteAction assertAction(TestCase testCase, int index, Class<?> commandType, ZooClient zooClient) {
        ZooExecuteAction action = (ZooExecuteAction) testCase.getActions().get(index);
        assertThat(action.getName()).isEqualTo("zookeeper-execute");
        assertThat(action.getZookeeperClient()).isSameAs(zooClient);
        assertThat(action.getCommand().getClass()).isEqualTo(commandType);
        return action;
    }

    private void awaitPort(int port) throws Exception {
        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", port), 500);
                return;
            } catch (Exception e) {
                Thread.sleep(100);
            }
        }
        throw new IllegalStateException("Embedded ZooKeeper server did not start listening on port " + port);
    }

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @ValueSource(classes = {
            CitrusZooTestcaseNamespaceHandler.class,
            ZooExecuteActionParser.class
    })
    void shouldMarkLegacyZooKeeperSpringXmlTypeDeprecated(Class<?> type) {
        Deprecated deprecation = type.getAnnotation(Deprecated.class);
        assertThat(deprecation).isNotNull();
        assertThat(deprecation.since()).isEqualTo("5.3.0");
    }

    @ParameterizedTest
    @ValueSource(classes = {
            CitrusZooConfigNamespaceHandler.class,
            ZooClientParser.class
    })
    void shouldRetainSharedZooKeeperSpringXmlType(Class<?> type) {
        assertThat(type.isAnnotationPresent(Deprecated.class)).isFalse();
    }
}
