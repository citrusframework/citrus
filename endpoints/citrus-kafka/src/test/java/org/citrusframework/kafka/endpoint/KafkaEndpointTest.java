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

package org.citrusframework.kafka.endpoint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import java.util.stream.Stream;

import org.citrusframework.context.TestContext;
import org.citrusframework.kafka.endpoint.selector.KafkaMessageSelectorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static java.lang.Boolean.FALSE;
import static java.lang.Boolean.TRUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static org.assertj.core.api.InstanceOfAssertFactories.OPTIONAL;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.citrusframework.kafka.message.KafkaMessageHeaders.KAFKA_PREFIX;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.util.ReflectionTestUtils.setField;

@SuppressWarnings({"unchecked", "removal"})
public class KafkaEndpointTest {

    @Test
    public void classHasBuilder() {
        assertThat(KafkaEndpoint.builder().build())
                .isInstanceOf(KafkaEndpoint.class);
    }

    @Test
    public void defaultConstructor_initializesKafkaEndpointConfiguration() {
        var fixture = new KafkaEndpoint();

        assertThat(fixture)
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull();
    }

    @Test
    public void newKafkaEndpoint_acceptsKafkaConsumer() {
        var kafkaConsumerMock = mock(org.apache.kafka.clients.consumer.KafkaConsumer.class);

        var fixture = KafkaEndpoint.newKafkaEndpoint(
                kafkaConsumerMock,
                null, null, null, null, null, null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::createConsumer)
                .isNotNull()
                .extracting(org.citrusframework.kafka.endpoint.KafkaConsumer::getConsumer)
                .isEqualTo(kafkaConsumerMock);
    }

    @Test
    public void newKafkaEndpoint_acceptsKafkaProducer() {
        var kafkaProducerMock = mock(org.apache.kafka.clients.producer.KafkaProducer.class);

        var fixture = KafkaEndpoint.newKafkaEndpoint(
                null,
                kafkaProducerMock,
                null, null, null, null, null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::createProducer)
                .isNotNull()
                .extracting(org.citrusframework.kafka.endpoint.KafkaProducer::getProducer)
                .isEqualTo(kafkaProducerMock);
    }

    static Stream<Arguments> defaultConsumerGroups() {
        return Stream.of(Arguments.of((Object) null), Arguments.of(FALSE));
    }

    @ParameterizedTest
    @MethodSource("defaultConsumerGroups")
    public void newKafkaEndpoint_usesDefaultConsumerGroup(Boolean useRandomConsumerGroup) {
        var fixture = KafkaEndpoint.newKafkaEndpoint(
                useRandomConsumerGroup,
                null, null, null, null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::getConsumerGroup)
                .asInstanceOf(STRING)
                .isNotEmpty()
                .isEqualTo("citrus_kafka_group");
    }

    @Test
    public void newKafkaEndpoint_isAbleToCreateRandomConsumerGroup() {
        var fixture = KafkaEndpoint.newKafkaEndpoint(
                TRUE,
                null, null, null, null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::getConsumerGroup)
                .asInstanceOf(STRING)
                .isNotEmpty()
                .startsWith(KAFKA_PREFIX)
                .hasSize(23)
                .containsPattern(".*[a-z]{10}$")
                // Make sure the random group id is propagated to new consumers
                .satisfies(
                        groupId -> assertThat(fixture.createConsumer().getConsumer())
                                .extracting("delegate")
                                .extracting("groupId")
                                .asInstanceOf(OPTIONAL)
                                .hasValue(groupId)
                );
    }

    @Test
    public void newKafkaEndpoint_acceptsServer() {
        var server = "localhost";

        var fixture = KafkaEndpoint.newKafkaEndpoint(
                null,
                server,
                null, null, null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::getBootstrapServers)
                .isEqualTo(server);
    }

    @Test
    public void newKafkaEndpoint_acceptsBootstrapServers() {
        var fixture = KafkaEndpoint.builder()
                .bootstrapServers("localhost:9094")
                .build();

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .satisfies(config -> {
                    assertThat(config.getBootstrapServers()).isEqualTo("localhost:9094");
                    assertThat(config.getServer()).isEqualTo("localhost:9094");
                });
    }

    @Test
    public void newKafkaEndpoint_acceptsTimeout() {
        var timeout = 1234L;

        var fixture = KafkaEndpoint.newKafkaEndpoint(
                null, null,
                timeout,
                null, null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::getTimeout)
                .isEqualTo(timeout);
    }

    @Test
    public void newKafkaEndpoint_acceptsTopic() {
        var topic = "citrus";

        var fixture = KafkaEndpoint.newKafkaEndpoint(
                null, null, null,
                topic,
                null, false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::getTopic)
                .isEqualTo(topic);
    }

    @Test
    public void newKafkaEndpoint_acceptsCustomStrategies() {
        var customStrategy = new KafkaMessageSelectorFactory.KafkaMessageSelectorFactories();
        customStrategy.put(mock(Predicate.class), mock(Function.class));

        var fixture = KafkaEndpoint.newKafkaEndpoint(
                null, null, null, null,
                customStrategy,
                false
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::getKafkaMessageSelectorFactory)
                .isNotNull()
                .extracting("customStrategies")
                .asInstanceOf(MAP)
                .hasSize(1);
    }

    @Test
    public void newKafkaEndpoint_acceptsThreadSafetyConfiguration() {
        var fixture = KafkaEndpoint.newKafkaEndpoint(
                null, null, null, null, null,
                true
        );

        assertThat(fixture)
                .isNotNull()
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isNotNull()
                .extracting(KafkaEndpointConfiguration::useThreadSafeConsumer)
                .isEqualTo(true);
    }

    @Test
    public void createConsumer_isMultipleInvocationAware() {
        var fixture = new KafkaEndpoint();

        var firstConsumer = fixture.createConsumer();
        var secondConsumer = fixture.createConsumer();

        assertThat(firstConsumer)
                .isNotNull();
        assertThat(secondConsumer)
                .isNotNull()
                .isSameAs(firstConsumer);
    }

    @Test
    public void createConsumer_returnsNewConsumers_inThreadSafeMode() {
        ThreadLocal<KafkaConsumer> threadLocalKafkaConsumerMock = mock();

        var kafkaConsumerMock = mock(KafkaConsumer.class);
        doReturn(kafkaConsumerMock).when(threadLocalKafkaConsumerMock).get();

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setUseThreadSafeConsumer(true);
        setField(fixture, "threadLocalKafkaConsumer", threadLocalKafkaConsumerMock, ThreadLocal.class);

        var consumer = fixture.createConsumer();

        assertThat(consumer)
                .isEqualTo(kafkaConsumerMock);
        verify(threadLocalKafkaConsumerMock).get();
    }

    @Test
    public void createConsumer_createsNonExistingConsumer_inThreadSafeMode() {
        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setUseThreadSafeConsumer(true);

        var firstConsumer = fixture.createConsumer();
        var secondConsumer = fixture.createConsumer();

        assertThat(firstConsumer)
                .isNotNull();
        assertThat(secondConsumer)
                .isNotNull()
                .isSameAs(firstConsumer);
    }

    @Test
    public void createProducer_isMultipleInvocationAware() {
        var fixture = new KafkaEndpoint();

        var firstProducer = fixture.createProducer();
        var secondProducer = fixture.createProducer();

        assertThat(firstProducer)
                .isNotNull();
        assertThat(secondProducer)
                .isNotNull()
                .isSameAs(firstProducer);
    }

    @Test
    public void getEndpointConfiguration_returnsInitialEndpointConfiguration() {
        var kafkaEndpointConfigurationMock = mock(KafkaEndpointConfiguration.class);

        var fixture = new KafkaEndpoint(kafkaEndpointConfigurationMock);

        assertThat(fixture)
                .extracting(KafkaEndpoint::getEndpointConfiguration)
                .isEqualTo(kafkaEndpointConfigurationMock);
    }

    @Test
    public void destroy_stopsKafkaConsumer() {
        var kafkaConsumerMock = mock(KafkaConsumer.class);

        var fixture = new KafkaEndpoint();
        setField(fixture, "kafkaConsumer", kafkaConsumerMock, KafkaConsumer.class);

        fixture.destroy();

        verify(kafkaConsumerMock).stop();
    }

    @Test
    public void destroy_stopsKafkaConsumer_inThreadSafeMode() {
        ThreadLocal<KafkaConsumer> threadLocalKafkaConsumerMock = mock();

        var kafkaConsumerMock = mock(KafkaConsumer.class);
        doReturn(kafkaConsumerMock).when(threadLocalKafkaConsumerMock).get();

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setUseThreadSafeConsumer(true);
        setField(fixture, "threadLocalKafkaConsumer", threadLocalKafkaConsumerMock, ThreadLocal.class);

        fixture.destroy();

        verify(kafkaConsumerMock).stop();
        verify(threadLocalKafkaConsumerMock).remove();
    }

    @Test
    public void initialize_resolvesVariablesInBootstrapServers() {
        var context = new TestContext();
        context.setVariable("servers", "broker1:9092,broker2:9092");

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setBootstrapServers("${servers}");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getBootstrapServers())
                .isEqualTo("broker1:9092,broker2:9092");
    }

    @Test
    public void initialize_resolvesVariablesInTopic() {
        var context = new TestContext();
        context.setVariable("topicName", "my-topic");

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setTopic("${topicName}");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getTopic())
                .isEqualTo("my-topic");
    }

    @Test
    public void initialize_resolvesVariablesInClientId() {
        var context = new TestContext();
        context.setVariable("clientId", "test-client");

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setClientId("${clientId}");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getClientId())
                .isEqualTo("test-client");
    }

    @Test
    public void initialize_resolvesVariablesInConsumerGroup() {
        var context = new TestContext();
        context.setVariable("group", "my-consumer-group");

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setConsumerGroup("${group}");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getConsumerGroup())
                .isEqualTo("my-consumer-group");
    }

    @Test
    public void initialize_resolvesVariablesInOffsetReset() {
        var context = new TestContext();
        context.setVariable("offsetReset", "latest");

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setOffsetReset("${offsetReset}");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getOffsetReset())
                .isEqualTo("latest");
    }

    @Test
    public void initialize_resolvesMixedContentWithVariables() {
        var context = new TestContext();
        context.setVariable("host", "broker1");
        context.setVariable("port", "9092");

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setBootstrapServers("${host}:${port}");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getBootstrapServers())
                .isEqualTo("broker1:9092");
    }

    @Test
    public void initialize_leavesLiteralsUnchanged() {
        var context = new TestContext();

        var fixture = new KafkaEndpoint();
        fixture.getEndpointConfiguration().setBootstrapServers("localhost:9092");
        fixture.getEndpointConfiguration().setTopic("test-topic");
        fixture.getEndpointConfiguration().setConsumerGroup("citrus_kafka_group");
        fixture.getEndpointConfiguration().setOffsetReset("earliest");

        fixture.initialize(context);

        assertThat(fixture.getEndpointConfiguration().getBootstrapServers()).isEqualTo("localhost:9092");
        assertThat(fixture.getEndpointConfiguration().getTopic()).isEqualTo("test-topic");
        assertThat(fixture.getEndpointConfiguration().getConsumerGroup()).isEqualTo("citrus_kafka_group");
        assertThat(fixture.getEndpointConfiguration().getOffsetReset()).isEqualTo("earliest");
    }

    @Test
    public void mistypedKeyHeaderNames_defaultsEmpty() {
        var fixture = new KafkaEndpointConfiguration();

        assertThat(fixture.getMistypedKeyHeaderNames()).isEmpty();
    }

    @Test
    public void mistypedKeyHeaderNames_normalizesInput() {
        var fixture = new KafkaEndpointConfiguration();

        fixture.setMistypedKeyHeaderNames(Arrays.asList(" CamelKafkaKey ", " ", "", "KafkaKey"));

        assertThat(fixture.getMistypedKeyHeaderNames())
                .containsExactly("CamelKafkaKey", "KafkaKey");
    }

    @Test
    public void mistypedKeyHeaderNames_getterReturnsImmutableCopy() {
        var fixture = new KafkaEndpointConfiguration();
        ArrayList<String> headerNames = new ArrayList<>();
        headerNames.add("CamelKafkaKey");
        fixture.setMistypedKeyHeaderNames(headerNames);

        headerNames.add("KafkaKey");

        assertThat(fixture.getMistypedKeyHeaderNames()).containsExactly("CamelKafkaKey");
        assertThat(org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> fixture.getMistypedKeyHeaderNames().add("KafkaKey"))).isNotNull();
    }

    @Test
    public void mistypedKeyHeaderNames_nullResetsToEmpty() {
        var fixture = new KafkaEndpointConfiguration();
        fixture.setMistypedKeyHeaderNames(List.of("CamelKafkaKey"));

        fixture.setMistypedKeyHeaderNames(null);

        assertThat(fixture.getMistypedKeyHeaderNames()).isEmpty();
    }
}
