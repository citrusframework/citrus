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

package org.citrusframework.camel.actions;

import org.citrusframework.api.yaml.TestVariable;

public enum CamelRunTestVariables implements TestVariable {
    PID("pid", ":", "OS process ID of the running Camel integration."),
    PROCESS("process", ":", "Process handle reference of the running Camel integration."),
    PORT("port", ".", "The HTTP port the Camel integration is listening on."),
    URL("url", ".", "The base URL of the Camel integration HTTP server (http://localhost:<port>).");

    private final String suffix;
    private final String separator;
    private final String description;

    CamelRunTestVariables(String suffix, String separator, String description) {
        this.suffix = suffix;
        this.separator = separator;
        this.description = description;
    }

    @Override
    public String variableName() {
        return "{integrationName}" + separator + suffix;
    }

    public String suffix() {
        return suffix;
    }

    public String separator() {
        return separator;
    }

    @Override
    public String description() {
        return description;
    }
}
