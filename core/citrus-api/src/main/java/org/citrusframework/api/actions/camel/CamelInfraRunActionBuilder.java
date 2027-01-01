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

package org.citrusframework.api.actions.camel;

import org.citrusframework.TestAction;

public interface CamelInfraRunActionBuilder<T extends TestAction, B extends CamelInfraRunActionBuilder<T, B>>
        extends CamelActionBuilderBase<T, B> {

    B service(String serviceName, String implementation);

    B service(String serviceName);

    B implementation(String implementation);

    B port(int port);

    B fixedPort(boolean fixedPort);

    /**
     * When enabled the test uses a running service that has been started with the Camel CLI, and does not stop it.
     * Starts the service when it is not running.
     *
     * <p>Default throws: out-of-tree builder implementations written before this method existed keep compiling
     * on upgrade and fail loudly only if actually called with reuse enabled.
     */
    default B reuse(boolean reuse) {
        throw new UnsupportedOperationException("Reusing running Camel infra services is not supported by "
                + getClass().getName() + "; override reuse(boolean)");
    }

    B autoRemove(boolean autoRemove);

    B dumpServiceOutput(boolean dumpServiceOutput);

    B catalog(String name);

    B catalog(Object catalog);
}
