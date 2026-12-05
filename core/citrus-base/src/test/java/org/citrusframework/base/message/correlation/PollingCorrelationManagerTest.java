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

package org.citrusframework.base.message.correlation;

import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.direct.DirectSyncEndpointConfiguration;
import org.citrusframework.exceptions.NoSuchCorrelationKeyException;
import org.citrusframework.message.correlation.DefaultCorrelationManager;
import org.citrusframework.message.correlation.ObjectStore;
import org.citrusframework.message.correlation.PollingCorrelationManager;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

public class PollingCorrelationManagerTest {

    @SuppressWarnings("unchecked")
    private ObjectStore<String> objectStore = Mockito.mock(ObjectStore.class);

    @Test
    public void testFind() {
        DirectSyncEndpointConfiguration pollableEndpointConfiguration = new DirectSyncEndpointConfiguration();
        pollableEndpointConfiguration.setPollingInterval(100L);
        pollableEndpointConfiguration.setTimeout(500L);

        PollingCorrelationManager<String> correlationManager = new PollingCorrelationManager<>(pollableEndpointConfiguration, "Try again");
        assertNull(correlationManager.find(""));

        correlationManager.store("foo", "bar");
        assertNull(correlationManager.find("bar"));
        assertEquals("bar", correlationManager.find("foo"));

        //2nd invocation with same correlation key
        assertNull(correlationManager.find("foo"));

        for (String key : new String[]{"1", "2", "3", "4", "5"}) {
            correlationManager.store(key, "value" + key);
        }

        for (String key : new String[]{"1", "5", "3", "2", "4"}) {
            assertEquals("value" + key, correlationManager.find(key));
            assertNull(correlationManager.find(key));
        }
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testFindWithRetry() {
        DirectSyncEndpointConfiguration pollableEndpointConfiguration = new DirectSyncEndpointConfiguration();
        pollableEndpointConfiguration.setPollingInterval(100L);
        pollableEndpointConfiguration.setTimeout(500L);

        PollingCorrelationManager<String> correlationManager = new PollingCorrelationManager<>(pollableEndpointConfiguration, "Try again");
        correlationManager.setObjectStore(objectStore);

        reset(objectStore);
        when(objectStore.remove("foo")).thenReturn(null).thenReturn("bar");
        assertEquals("bar", correlationManager.find("foo"));

    }

    @SuppressWarnings("unchecked")
    @Test
    public void testNotFindWithRetry() {
        DirectSyncEndpointConfiguration pollableEndpointConfiguration = new DirectSyncEndpointConfiguration();
        pollableEndpointConfiguration.setPollingInterval(100L);
        pollableEndpointConfiguration.setTimeout(300L);

        PollingCorrelationManager<String> correlationManager = new PollingCorrelationManager<>(pollableEndpointConfiguration, "Try again");
        correlationManager.setObjectStore(objectStore);

        reset(objectStore);
        when(objectStore.remove("foo")).thenReturn(null);
        assertNull(correlationManager.find("foo"));

    }

    @Test
    public void testGetCorrelationKey() {
        DirectSyncEndpointConfiguration pollableEndpointConfiguration = new DirectSyncEndpointConfiguration();
        PollingCorrelationManager<String> correlationManager = new PollingCorrelationManager<>(pollableEndpointConfiguration, "Try again");

        TestContext context = new TestContext();
        correlationManager.saveCorrelationKey("correlationKeyName", "correlationKey", context);
        assertEquals("correlationKey", correlationManager.getCorrelationKey("correlationKeyName", context));

        NoSuchCorrelationKeyException exception = assertThrows(NoSuchCorrelationKeyException.class,
                () -> correlationManager.getCorrelationKey("unknownKeyName", context));
        assertEquals("Failed to get correlation key for 'unknownKeyName'", exception.getMessage());
    }

    @Test
    public void testGetCorrelationKeyWithoutPolling() {
        DefaultCorrelationManager<String> correlationManager = new DefaultCorrelationManager<>();

        TestContext context = new TestContext();
        correlationManager.saveCorrelationKey("correlationKeyName", "correlationKey", context);
        assertEquals("correlationKey", correlationManager.getCorrelationKey("correlationKeyName", context));

        NoSuchCorrelationKeyException exception = assertThrows(NoSuchCorrelationKeyException.class,
                () -> correlationManager.getCorrelationKey("unknownKeyName", context));
        assertEquals("Failed to get correlation key for 'unknownKeyName'", exception.getMessage());
    }
}
