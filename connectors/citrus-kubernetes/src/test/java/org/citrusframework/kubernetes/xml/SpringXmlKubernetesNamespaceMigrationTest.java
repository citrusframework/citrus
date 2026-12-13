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

package org.citrusframework.kubernetes.xml;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.citrusframework.TestCase;
import org.citrusframework.TestAction;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.context.TestContext;
import org.citrusframework.kubernetes.actions.CreateResourceAction;
import org.citrusframework.kubernetes.actions.DeletePodAction;
import org.citrusframework.kubernetes.actions.DeleteServiceAction;
import org.citrusframework.kubernetes.actions.KubernetesExecuteAction;
import org.citrusframework.kubernetes.client.KubernetesClient;
import org.citrusframework.kubernetes.command.GetPod;
import org.citrusframework.kubernetes.command.Info;
import org.citrusframework.kubernetes.command.ListPods;
import org.citrusframework.kubernetes.config.handler.CitrusKubernetesConfigNamespaceHandler;
import org.citrusframework.kubernetes.config.handler.CitrusKubernetesTestcaseNamespaceHandler;
import org.citrusframework.kubernetes.config.xml.CreatePodActionParser;
import org.citrusframework.kubernetes.config.xml.CreateServiceActionParser;
import org.citrusframework.kubernetes.config.xml.K8sClientConfig;
import org.citrusframework.kubernetes.config.xml.KubernetesClientParser;
import org.citrusframework.kubernetes.config.xml.KubernetesExecuteActionParser;
import org.citrusframework.kubernetes.message.KubernetesMessageHeaders;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrates a legacy Kubernetes Spring XML test with the namespace migration tool from #2219
 * and loads the result with citrus-spring-xml. Execution needs a reachable Kubernetes cluster,
 * so this test verifies the migrated test case loading and the wiring/state of the built actions instead.
 */
class SpringXmlKubernetesNamespaceMigrationTest {

    @Test
    void shouldLoadNamespaceMigratedKubernetesTest() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/kubernetes/xml/LegacyKubernetesSpring.xml")
            .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("<k8s:");
        assertThat(countOccurrences(migrated, "<kubernetes")).isEqualTo(7);
        assertThat(countOccurrences(migrated, "client=\"k8sClient\"")).isEqualTo(7);
        assertThat(countOccurrences(migrated, "<create-resource")).isEqualTo(2);
        assertThat(countOccurrences(migrated, "namespace=\"myNamespace\"")).isEqualTo(4);
        assertThat(countOccurrences(migrated, "name=\"myPod\"")).isEqualTo(2);
        assertThat(migrated)
            .contains("http://citrusframework.org/schema/xml/testcase")
            .contains("<description>Ping the Kubernetes API</description>")
            .contains("result=\"{&quot;kind&quot;: &quot;info&quot;}\"")
            .contains("<info")
            .contains("<list-pods")
            .contains("<get-pod")
            .contains("<delete-pod")
            .contains("<delete-service")
            .contains("label=\"app=todo\"")
            .contains("file=\"classpath:templates/hello-netty.yml\"")
            .contains("file=\"classpath:templates/hello-service.yml\"")
            .contains("auto-remove=\"false\"")
            .contains("path=\"$.kind\"")
            .contains("value=\"info\"");

        try (GenericXmlApplicationContext applicationContext = new GenericXmlApplicationContext(
                new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            KubernetesClient k8sClient = applicationContext.getBean("k8sClient", KubernetesClient.class);
            assertThat(k8sClient).isNotNull();

            TestContext context = new TestContext();
            context.setEndpointFactory(new DefaultEndpointFactory());
            context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));
            assertThat(context.getReferenceResolver().resolve("k8sClient", KubernetesClient.class)).isSameAs(k8sClient);

            TestCase testCase = applicationContext.getBean("LegacyKubernetesSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).hasSize(7);

            var fabric8Client = k8sClient.getClient();

            KubernetesExecuteAction info = assertAction(testCase.getActions().get(0), KubernetesExecuteAction.class, "kubernetes-execute");
            assertThat(info.getKubernetesClient()).isSameAs(k8sClient);
            assertThat(info.getDescription()).isEqualTo("Ping the Kubernetes API");
            assertThat(info.getCommand()).isInstanceOf(Info.class);
            assertThat(info.getCommand().getParameters()).isEmpty();
            assertThat(info.getCommandResult()).isEqualTo("{\"kind\": \"info\"}");
            assertThat(info.getCommandResultExpressions()).containsEntry("$.kind", "info");

            KubernetesExecuteAction listPods = assertAction(testCase.getActions().get(1), KubernetesExecuteAction.class, "kubernetes-execute");
            assertThat(listPods.getKubernetesClient()).isSameAs(k8sClient);
            assertThat(listPods.getCommand()).isInstanceOf(ListPods.class);
            assertThat(listPods.getCommand().getParameters())
                .containsEntry(KubernetesMessageHeaders.LABEL, "app=todo")
                .containsEntry(KubernetesMessageHeaders.NAMESPACE, "myNamespace");

            KubernetesExecuteAction getPod = assertAction(testCase.getActions().get(2), KubernetesExecuteAction.class, "kubernetes-execute");
            assertThat(getPod.getKubernetesClient()).isSameAs(k8sClient);
            assertThat(getPod.getCommand()).isInstanceOf(GetPod.class);
            assertThat(getPod.getCommand().getParameters())
                .containsEntry(KubernetesMessageHeaders.NAME, "myPod")
                .containsEntry(KubernetesMessageHeaders.NAMESPACE, "myNamespace");

            CreateResourceAction createPod = assertAction(testCase.getActions().get(3), CreateResourceAction.class, "kubernetes:create-resource");
            assertThat(createPod.getKubernetesClient()).isSameAs(fabric8Client);
            assertThat(createPod.getNamespace()).isEqualTo("default");
            assertThat(createPod.isAutoRemoveResources()).isFalse();
            assertThat(ReflectionTestUtils.getField(createPod, "resourcePath")).isEqualTo("classpath:templates/hello-netty.yml");

            CreateResourceAction createService = assertAction(testCase.getActions().get(4), CreateResourceAction.class, "kubernetes:create-resource");
            assertThat(createService.getKubernetesClient()).isSameAs(fabric8Client);
            assertThat(createService.getNamespace()).isEqualTo("default");
            assertThat(createService.isAutoRemoveResources()).isFalse();
            assertThat(ReflectionTestUtils.getField(createService, "resourcePath")).isEqualTo("classpath:templates/hello-service.yml");

            DeletePodAction deletePod = assertAction(testCase.getActions().get(5), DeletePodAction.class, "kubernetes:delete-pod");
            assertThat(deletePod.getKubernetesClient()).isSameAs(fabric8Client);
            assertThat(deletePod.getNamespace()).isEqualTo("myNamespace");
            assertThat(ReflectionTestUtils.getField(deletePod, "podName")).isEqualTo("myPod");

            DeleteServiceAction deleteService = assertAction(testCase.getActions().get(6), DeleteServiceAction.class, "kubernetes:delete-service");
            assertThat(deleteService.getKubernetesClient()).isSameAs(fabric8Client);
            assertThat(deleteService.getNamespace()).isEqualTo("myNamespace");
            assertThat(deleteService.getServiceName()).isEqualTo("myService");
        }
    }

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @ValueSource(classes = {CitrusKubernetesTestcaseNamespaceHandler.class, CreatePodActionParser.class,
        CreateServiceActionParser.class, KubernetesExecuteActionParser.class})
    void shouldMarkLegacyKubernetesSpringXmlTypeDeprecated(Class<?> type) {
        Deprecated deprecation = type.getAnnotation(Deprecated.class);
        assertThat(deprecation).isNotNull();
        assertThat(deprecation.since()).isEqualTo("5.3.0");
    }

    @ParameterizedTest
    @ValueSource(classes = {CitrusKubernetesConfigNamespaceHandler.class, KubernetesClientParser.class, K8sClientConfig.class})
    void shouldRetainSharedKubernetesSpringXmlType(Class<?> type) {
        assertThat(type.isAnnotationPresent(Deprecated.class)).isFalse();
    }

    private static <T extends TestAction> T assertAction(TestAction action, Class<T> type, String name) {
        assertThat(action).isInstanceOf(type);
        assertThat(action.getName()).isEqualTo(name);
        return type.cast(action);
    }

    private static int countOccurrences(String text, String token) {
        return text.split(Pattern.quote(token), -1).length - 1;
    }
}
