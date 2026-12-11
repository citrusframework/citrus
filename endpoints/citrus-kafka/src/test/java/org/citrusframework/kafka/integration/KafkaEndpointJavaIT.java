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

package org.citrusframework.kafka.integration;

import java.time.Duration;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.citrusframework.GherkinTestActionRunner;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.exceptions.ActionTimeoutException;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.annotations.internal.GitHubIssue;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.kafka.endpoint.KafkaEndpoint;
import org.citrusframework.kafka.endpoint.selector.KafkaMessageByHeaderSelector;
import org.citrusframework.kafka.endpoint.selector.KafkaMessageSelector;
import org.citrusframework.kafka.message.KafkaMessage;
import org.citrusframework.spi.BindToRegistry;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.test.context.ContextConfiguration;

import static java.util.Objects.nonNull;
import static org.citrusframework.kafka.endpoint.KafkaMessageFilter.kafkaMessageFilter;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageByHeaderSelector.ValueMatchingStrategy.ENDS_WITH;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageByHeaderSelector.ValueMatchingStrategy.STARTS_WITH;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageByHeaderSelector.kafkaHeaderContains;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageByHeaderSelector.kafkaHeaderEquals;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageByKeySelector.kafkaKeyEquals;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageSelectorFactory.KafkaMessageSelectorFactories.factoryWithKafkaMessageSelector;
import static org.citrusframework.kafka.integration.KafkaEndpointJavaIT.KafkaMessageByTopicSelector.TOPIC_FILTER_KEY;

@CitrusSpringSupport
@ContextConfiguration(classes = CitrusSpringConfig.class)
@Isolated("ITs share one embedded Kafka broker on fixed port 9092 with topics hello/test")
public class KafkaEndpointJavaIT implements TestActionSupport {

    @BindToRegistry
    private final KafkaEndpoint kafkaWithRandomConsumerGroupEndpoint = KafkaEndpoint.builder()
            .randomConsumerGroup(true)
            .topic(getClass().getSimpleName())
            .useThreadSafeConsumer()
            .build();

    @Test
    @CitrusTest
    public void findKafkaEvent_headerEquals_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_headerEquals_citrus_DSL";

        var key = "Name";
        var value = "Bilbo";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaHeaderEquals(key, value))
                                        .build()
                        )
                        .message()
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_headerContains_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_headerContains_citrus_DSL";

        var key = "Name";
        var value = "Frodo";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaHeaderContains(key, "odo"))
                                        .build()
                        )
                        .message()
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_headerStartsWith_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_headerStartsWith_citrus_DSL";

        var key = "Name";
        var value = "Galadriel";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(
                                                KafkaMessageByHeaderSelector.builder()
                                                        .key(key)
                                                        .value("Gala")
                                                        .valueMatchingStrategy(STARTS_WITH)
                                                        .build()
                                        )
                                        .build()
                        )
                        .message()
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_customSelector_byTopic_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var messageKey = "important random key";
        var body = "findKafkaEvent_customSelector_byTopic_citrus_DSL";

        kafkaWithRandomConsumerGroupEndpoint.getEndpointConfiguration()
                .getKafkaMessageSelectorFactory()
                .setCustomStrategies(
                        factoryWithKafkaMessageSelector(
                                messageSelectors -> messageSelectors.containsKey(TOPIC_FILTER_KEY),
                                messageSelectors -> new KafkaMessageByTopicSelector((String) messageSelectors.get(TOPIC_FILTER_KEY))
                        )
                );

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).messageKey(messageKey))
        );

        runner.then(
                receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(
                                                new KafkaMessageByTopicSelector(messageKey)
                                        )
                                        .build()
                        )
                        .message()
                        .body(body)
        );
    }

    record KafkaMessageByTopicSelector(String topic) implements KafkaMessageSelector<String> {
        static final String TOPIC_FILTER_KEY = "topic-filter";

        @Override
        public boolean matches(ConsumerRecord<Object, Object> consumerRecord) {
            return nonNull(consumerRecord.key()) && consumerRecord.key().equals(topic);
        }

        @Override
        public Map<String, String> asSelector() {
            return Map.of(TOPIC_FILTER_KEY, topic);
        }
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_headerEndsWith_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_headerEndsWith_citrus_DSL";

        var key = "Name";
        var value = "Celeborn";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(
                                                KafkaMessageByHeaderSelector.builder()
                                                        .key(key)
                                                        .value("born")
                                                        .valueMatchingStrategy(ENDS_WITH)
                                                        .build()
                                        )
                                        .build()
                        )
                        .message()
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_nothingFound_noMatch_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_nothingFound_noMatch_citrus_DSL";

        var key = "Name";
        var value = "Elrond";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                assertException()
                    .exception(ActionTimeoutException.class)
                    .message("@startsWith(Action timeout after 5000 milliseconds)@")
                    .when(receive(kafkaWithRandomConsumerGroupEndpoint)
                        .timeout(5000)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaHeaderEquals(key, "Arwen"))
                                        .build()
                        )
                        .message()
                        .body(body)
                    )
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_nothingFound_outsideLookbackWindow_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_nothingFound_outsideLookbackWindow_citrus_DSL";

        var key = "Name";
        var value = "Gimli";

        runner.given(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.when(sleep().seconds(2));

        runner.then(
                assertException()
                    .exception(ActionTimeoutException.class)
                    .message("@startsWith(Action timeout after 5000 milliseconds)@")
                    .when(receive(kafkaWithRandomConsumerGroupEndpoint)
                        .timeout(5000)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaHeaderEquals(key, value))
                                        .build()
                        )
                        .message()
                        .body(body)
                    )
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_duplicateEntriesFound_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_duplicateEntriesFound_citrus_DSL";

        var key = "Name";

        runner.given(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, "Gandalf the Grey"))
        );

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, "Gandalf the White"))
        );

        runner.then(
                assertException()
                    .exception(CitrusRuntimeException.class)
                    .message("@startsWith(More than one matching record found in topic)@")
                    .when(receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaHeaderContains(key, "Gandalf"))
                                        .build()
                        )
                        .message()
                        .body(body)
                    )
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_headerEquals_java_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_headerEquals_java_DSL";

        var key = "Name";
        var value = "Gollum";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                kafkaWithRandomConsumerGroupEndpoint.findKafkaEventHeaderEquals(Duration.ofSeconds(1L), key, value)
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_keyEquals_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var messageKey = "built-in-key-selector";
        var body = "findKafkaEvent_keyEquals_citrus_DSL";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).messageKey(messageKey))
        );

        runner.then(
                receive(kafkaWithRandomConsumerGroupEndpoint)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaKeyEquals(messageKey))
                                        .build()
                        )
                        .message()
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void findKafkaEvent_keyEquals_java_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var messageKey = "built-in-key-selector-java";
        var body = "findKafkaEvent_keyEquals_java_DSL";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).messageKey(messageKey))
        );

        runner.then(
                kafkaWithRandomConsumerGroupEndpoint.findKafkaEventKeyEquals(Duration.ofSeconds(1L), messageKey)
                        .body(body)
        );
    }

    @Test
    @CitrusTest
    public void shutdown_afterTimeout_isThreadSafe(@CitrusResource GherkinTestActionRunner runner) {
        KafkaEndpoint kafkaEndpoint = KafkaEndpoint.builder()
                .randomConsumerGroup(true)
                .topic("names")
                .useThreadSafeConsumer()
                .build();

        var body = "shutdown_afterTimeout_isThreadSafe";

        var key = "Name";
        var value = "Aragorn";

        runner.when(
                send(kafkaEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, value))
        );

        runner.then(
                assertException()
                    .exception(ActionTimeoutException.class)
                    .message("Action timeout after 2000 milliseconds. Failed to receive message on endpoint: 'names'")
                    .when(receive(kafkaEndpoint)
                        .timeout(2000)
                        .selector(
                                kafkaMessageFilter()
                                        .eventLookbackWindow(Duration.ofSeconds(1L))
                                        .kafkaMessageSelector(kafkaHeaderEquals(key, "Samwise"))
                                        .pollTimeout(Duration.ofSeconds(4)) // Note that pollTimeout > overall receive timeout
                                        .build()
                        )
                        .message()
                        .body(body)
                    )
        );
    }

    @Test
    @CitrusTest
    @GitHubIssue(2239)
    public void findKafkaEvent_publishedAfterReceiveStarted_citrus_DSL(@CitrusResource GherkinTestActionRunner runner) {
        var body = "findKafkaEvent_publishedAfterReceiveStarted_citrus_DSL";

        var key = "Name";
        var value = "Legolas";

        runner.when(
                parallel()
                        .actions(
                                sequential()
                                        .actions(
                                                sleep().seconds(2),
                                                send(kafkaWithRandomConsumerGroupEndpoint)
                                                        .message(new KafkaMessage(body).setHeader(key, value))
                                        ),
                                receive(kafkaWithRandomConsumerGroupEndpoint)
                                        .timeout(10000)
                                        .selector(
                                                kafkaMessageFilter()
                                                        .eventLookbackWindow(Duration.ofSeconds(5L))
                                                        .kafkaMessageSelector(kafkaHeaderEquals(key, value))
                                                        .build()
                                        )
                                        .message()
                                        .body(body)
                        )
        );
    }

    @Test
    @CitrusTest
    @GitHubIssue(1281)
    public void threadSafetyOfKafkaConsumer_onParallelAccess(@CitrusResource GherkinTestActionRunner runner) {
        var body = "parallel_access_thread_safety";

        var key = "Name";

        var brother1 = "Elladan";
        var brother2 = "Elrohir";

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, brother1))
        );

        runner.when(
                send(kafkaWithRandomConsumerGroupEndpoint)
                        .message(new KafkaMessage(body).setHeader(key, brother2))
        );

        runner.then(
                parallel()
                        .actions(
                                kafkaWithRandomConsumerGroupEndpoint.findKafkaEventHeaderEquals(Duration.ofSeconds(1L), key, brother1)
                                        .body(body),
                                kafkaWithRandomConsumerGroupEndpoint.findKafkaEventHeaderEquals(Duration.ofSeconds(1L), key, brother2)
                                        .body(body)
                        )
        );
    }
}
