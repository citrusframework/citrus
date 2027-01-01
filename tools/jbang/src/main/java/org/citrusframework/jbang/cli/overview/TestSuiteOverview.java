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

package org.citrusframework.jbang.cli.overview;

import java.util.List;
import java.util.Map;

/**
 * Aggregated overview of Citrus test sources found in a directory.
 */
public record TestSuiteOverview(
        String directory,
        int totalTestFiles,
        Map<String, Integer> testFilesByDsl,
        List<EndpointSummary> endpoints,
        Map<String, Integer> validations,
        Map<String, Integer> testActions,
        Map<String, Integer> protocols,
        List<ExternalDependencySummary> externalDependencies,
        List<String> warnings) {

    public record EndpointSummary(String name, int count, String protocol) {
    }

    public record ExternalDependencySummary(String name, int count, List<String> details) {
    }
}
