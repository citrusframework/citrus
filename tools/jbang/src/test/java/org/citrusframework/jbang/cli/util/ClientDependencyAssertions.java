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

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Assertions;

/**
 * Assertions on the client dependencies that the code analyzers add, such as JMS clients and JDBC drivers.
 */
final class ClientDependencyAssertions {

    /** A version the build filled in, not a left over Maven placeholder. */
    static final String MANAGED_VERSION = "\\d+(\\.\\d+)+";

    static final String ARTEMIS_CLIENT = "org.apache.artemis:artemis-jakarta-client";
    static final String ACTIVEMQ_CLIENT = "org.apache.activemq:activemq-client";
    static final String IBM_MQ_CLIENT = "com.ibm.mq:com.ibm.mq.jakarta.client";
    static final String POSTGRESQL_DRIVER = "org.postgresql:postgresql";

    private ClientDependencyAssertions() {
    }

    static void assertSingleClientDependency(Set<String> dependencies, String groupArtifact, String versionRegex) {
        List<String> matching = dependencies.stream()
                .filter(dependency -> dependency.startsWith(groupArtifact + ":"))
                .toList();
        Assertions.assertEquals(1, matching.size(), "Expected one '%s' dependency in %s".formatted(groupArtifact, dependencies));
        String version = matching.get(0).substring(groupArtifact.length() + 1);
        Assertions.assertTrue(version.matches(versionRegex), "Unexpected version '%s' of '%s'".formatted(version, groupArtifact));
    }

    static void assertNoClientDependency(Set<String> dependencies) {
        Assertions.assertTrue(dependencies.stream().noneMatch(dependency ->
                dependency.startsWith(ARTEMIS_CLIENT + ":")
                        || dependency.startsWith(ACTIVEMQ_CLIENT + ":")
                        || dependency.startsWith(IBM_MQ_CLIENT + ":")), dependencies.toString());
    }
}
