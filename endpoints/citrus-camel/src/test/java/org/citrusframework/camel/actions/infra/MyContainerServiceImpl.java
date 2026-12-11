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

package org.citrusframework.camel.actions.infra;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fake container infra service. Shutting the service down clears the container logs,
 * like a removed container whose logs can no longer be read.
 */
public class MyContainerServiceImpl implements MyContainerService {

    final FakeContainer container = new FakeContainer();
    final AtomicBoolean initialized = new AtomicBoolean(false);
    final AtomicBoolean shutdown = new AtomicBoolean(false);

    @Override
    public void initialize() {
        initialized.set(true);
        container.setRunning(true);
    }

    @Override
    public void shutdown() {
        shutdown.set(true);
        container.setRunning(false);
        container.setLogs("");
    }

    @Override
    public FakeContainer getContainer() {
        return container;
    }
}
