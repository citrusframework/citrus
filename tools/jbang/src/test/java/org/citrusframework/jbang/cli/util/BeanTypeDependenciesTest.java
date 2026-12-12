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

package org.citrusframework.jbang.cli.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class BeanTypeDependenciesTest {

    @ParameterizedTest
    @CsvSource({
            "org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory, org.apache.artemis:artemis-jakarta-client",
            "org.apache.activemq.artemis.jms.client.ActiveMQXAConnectionFactory, org.apache.artemis:artemis-jakarta-client",
            "org.apache.activemq.ActiveMQConnectionFactory, org.apache.activemq:activemq-client",
            "org.apache.activemq.ActiveMQSslConnectionFactory, org.apache.activemq:activemq-client",
            "com.ibm.mq.jakarta.jms.MQConnectionFactory, com.ibm.mq:com.ibm.mq.jakarta.client",
            "com.ibm.mq.jakarta.jms.MQQueueConnectionFactory, com.ibm.mq:com.ibm.mq.jakarta.client"
    })
    public void shouldResolveClientArtifactWithManagedVersion(String beanType, String groupArtifact) {
        Optional<String> dependency = BeanTypeDependencies.resolve(beanType);

        Assertions.assertTrue(dependency.isPresent(), "No client artifact for bean type " + beanType);
        Assertions.assertTrue(dependency.get().startsWith(groupArtifact + ":"), dependency.get());

        String version = dependency.get().substring(groupArtifact.length() + 1);
        Assertions.assertTrue(version.matches(ClientDependencyAssertions.MANAGED_VERSION),
                "Expected a version filled in by the build, but was '%s'".formatted(version));
    }

    @Test
    public void shouldNotResolveUnknownBeanTypes() {
        Assertions.assertTrue(BeanTypeDependencies.resolve("org.citrusframework.validation.DefaultTextEqualsMessageValidator").isEmpty());
        Assertions.assertTrue(BeanTypeDependencies.resolve("org.apache.activemq.artemis.core.server.ActiveMQServer").isEmpty());
        Assertions.assertTrue(BeanTypeDependencies.resolve("org.apache.activemq.command.ActiveMQQueue").isEmpty());
        Assertions.assertTrue(BeanTypeDependencies.resolve("").isEmpty());
        Assertions.assertTrue(BeanTypeDependencies.resolve(null).isEmpty());
    }

    @Test
    public void shouldResolveDependenciesOfBeanTypes() {
        Set<String> dependencies = BeanTypeDependencies.resolveAll(Set.of(
                "org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory",
                "org.apache.activemq.artemis.jms.client.ActiveMQQueue",
                "org.citrusframework.yaml.actions.FooBean"));

        Assertions.assertEquals(1, dependencies.size(), dependencies.toString());
        Assertions.assertTrue(dependencies.iterator().next().startsWith("org.apache.artemis:artemis-jakarta-client:"));
    }

    @Test
    public void shouldAddInferredDependencyOnlyWhenNoDeclaredDependencyNamesSameArtifact() {
        Set<String> declared = new HashSet<>(Set.of("org.apache.artemis:artemis-jakarta-client:2.40.0"));

        BeanTypeDependencies.addIfAbsent(declared, Set.of(
                "org.apache.artemis:artemis-jakarta-client:2.57.0",
                "com.ibm.mq:com.ibm.mq.jakarta.client:10.0.1.0"));

        Assertions.assertEquals(Set.of(
                "org.apache.artemis:artemis-jakarta-client:2.40.0",
                "com.ibm.mq:com.ibm.mq.jakarta.client:10.0.1.0"), declared);
    }

    @Test
    public void shouldExtractGroupAndArtifact() {
        Assertions.assertEquals("org.foo:bar", BeanTypeDependencies.groupArtifact("org.foo:bar:1.0"));
        Assertions.assertEquals("org.foo:bar", BeanTypeDependencies.groupArtifact("mvn:org.foo:bar:1.0"));
        Assertions.assertEquals("org.foo:bar", BeanTypeDependencies.groupArtifact(" org.foo:bar "));
    }

    @ParameterizedTest
    @CsvSource({
            "org.apache.artemis:artemis-jakarta-client:2.57.0, org.apache.activemq:artemis-jakarta-client:2.38.0",
            "org.apache.artemis:artemis-jakarta-client:2.57.0, org.apache.artemis:artemis-jakarta-client-all:2.57.0",
            "org.apache.artemis:artemis-jakarta-client:2.57.0, org.apache.activemq:artemis-jakarta-client-all:2.38.0",
            "org.apache.activemq:activemq-client:6.4.0, org.apache.activemq:activemq-client-jakarta:5.18.6",
            "org.apache.activemq:activemq-client:6.4.0, org.apache.activemq:activemq-all:6.4.0"
    })
    public void shouldTreatOtherArtifactOfSameClientAsDeclared(String inferred, String declared) {
        Assertions.assertTrue(BeanTypeDependencies.isDeclared(inferred, List.of(declared)),
                "'%s' should count as declared by '%s'".formatted(inferred, declared));
    }

    @Test
    public void shouldNotTreatArtifactOfOtherClientAsDeclared() {
        Assertions.assertFalse(BeanTypeDependencies.isDeclared("org.apache.artemis:artemis-jakarta-client:2.57.0",
                List.of("org.apache.activemq:activemq-client:6.4.0", "com.ibm.mq:com.ibm.mq.jakarta.client:10.0.1.0")));
        Assertions.assertFalse(BeanTypeDependencies.isDeclared("org.apache.activemq:activemq-client:6.4.0",
                List.of("org.apache.activemq:artemis-jakarta-client:2.38.0")));
    }

    @Test
    public void shouldShipClassNamePrefixesThatDoNotOverlap() throws IOException {
        Properties mappings = new Properties();
        try (InputStream in = BeanTypeDependencies.class.getResourceAsStream(BeanTypeDependencies.RESOURCE_PATH)) {
            Assertions.assertNotNull(in, BeanTypeDependencies.RESOURCE_PATH);
            mappings.load(in);
        }

        List<String> prefixes = List.copyOf(mappings.stringPropertyNames());
        Assertions.assertFalse(prefixes.isEmpty());
        for (String prefix : prefixes) {
            for (String other : prefixes) {
                Assertions.assertTrue(prefix.equals(other) || !other.startsWith(prefix),
                        "Prefix '%s' overlaps with '%s', so the client of a bean type would be ambiguous".formatted(prefix, other));
            }
        }
    }
}
