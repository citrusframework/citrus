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

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndTimestamp;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.record.TimestampType;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.MessageTimeoutException;
import org.citrusframework.kafka.endpoint.selector.KafkaMessageSelector;
import org.citrusframework.message.MessageSelectorBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static java.lang.Thread.currentThread;
import static java.util.Collections.emptySet;
import static java.util.Collections.singletonMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.citrusframework.kafka.endpoint.selector.KafkaMessageByHeaderSelector.kafkaHeaderEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

@SuppressWarnings("unchecked")
@ExtendWith(MockitoExtension.class)
public class KafkaMessageFilteringConsumerTest {

    private static final Long TIMEOUT = 10_000L;

    @Mock
    private TestContext testContextMock;

    @Test
    public void builder() {
        var eventLookbackWindow = Duration.ofSeconds(5);
        var kafkaConsumer = mock(KafkaConsumer.class);
        var kafkaMessageSelectorMock = mock(KafkaMessageSelector.class);
        var pollTimeout = Duration.ofSeconds(1);

        var fixture = KafkaMessageFilteringConsumer.builder()
                .consumer(kafkaConsumer)
                .eventLookbackWindow(eventLookbackWindow)
                .kafkaMessageSelector(kafkaMessageSelectorMock)
                .pollTimeout(pollTimeout)
                .build();

        assertThat(fixture).satisfies(
                c -> assertThat(c.getConsumer()).isEqualTo(kafkaConsumer),
                c -> assertThat(c.getKafkaMessageFilter())
                        .satisfies(
                                s -> assertThat(s.getEventLookbackWindow()).isEqualTo(eventLookbackWindow),
                                s -> assertThat(s.getKafkaMessageSelector()).isEqualTo(kafkaMessageSelectorMock),
                                s -> assertThat(s.getPollTimeout()).isEqualTo(pollTimeout)
                        )
        );
    }

    static Stream<Arguments> nullishConsumerSelector() {
        return Stream.of(
                Arguments.of(Duration.ofSeconds(5), mock(KafkaMessageSelector.class), null),
                Arguments.of(Duration.ofSeconds(5), null, Duration.ofSeconds(1)),
                Arguments.of(null, mock(KafkaMessageSelector.class), Duration.ofSeconds(1))
        );
    }

    @ParameterizedTest
    @MethodSource("nullishConsumerSelector")
    public void builder_requiresOneNonNullArgument_toBuildKafkaConsumerSelector(
            Duration eventLookbackWindow,
            KafkaMessageSelector<?> kafkaMessageSelector,
            Duration pollTimeout) {
        var fixture = KafkaMessageFilteringConsumer.builder()
                .eventLookbackWindow(eventLookbackWindow)
                .kafkaMessageSelector(kafkaMessageSelector)
                .pollTimeout(pollTimeout)
                .build();

        assertThat(fixture.getKafkaMessageFilter())
                .satisfies(
                        s -> assertThat(s.getEventLookbackWindow()).isEqualTo(eventLookbackWindow),
                        s -> assertThat(s.getKafkaMessageSelector()).isEqualTo(kafkaMessageSelector),
                        s -> assertThat(s.getPollTimeout()).isEqualTo(pollTimeout)
                );
    }

    static Stream<Arguments> emptyStrings() {
        return Stream.of(Arguments.of((Object) null), Arguments.of(""));
    }

    @ParameterizedTest
    @MethodSource("emptyStrings")
    public void receive_throwsException_whenNoSelectorGiven(String selector) {
        var fixture = KafkaMessageFilteringConsumer.builder()
                .build();

        assertThatThrownBy(() -> fixture.receive(selector, testContextMock, TIMEOUT))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Cannot invoke filtering kafka message consumer without selectors");
    }

    @ParameterizedTest
    @MethodSource("emptyStrings")
    public void receive_doesNotThrowException_whenNoSelectorGiven_butKafkaConsumerSelectorPresent(String selector) {
        var kafkaMessageFilterTest = mock(KafkaMessageFilter.class);

        var randomUUID = UUID.randomUUID().toString();
        doThrow(new CitrusRuntimeException(randomUUID)).when(kafkaMessageFilterTest).sanitize();

        var fixture = KafkaMessageFilteringConsumer.builder()
                .build();

        setField(fixture, "kafkaMessageFilter", kafkaMessageFilterTest, KafkaMessageFilter.class);

        assertThatThrownBy(() -> fixture.receive(selector, testContextMock, TIMEOUT))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage(randomUUID);
    }

    @Test
    public void receive_parsesSelectorString() {
        var kafkaMessageFilterMock = mock(KafkaMessageFilter.class);

        var fixture = KafkaMessageFilteringConsumer.builder()
                .endpointConfiguration(new KafkaEndpointConfiguration())
                .build();

        setField(fixture, "kafkaMessageFilter", kafkaMessageFilterMock, KafkaMessageFilter.class);

        var kafkaMessageSelector = KafkaMessageFilter.kafkaMessageFilter()
                .eventLookbackWindow(Duration.ofSeconds(1L))
                .kafkaMessageSelector(kafkaHeaderEquals("foo", "bar"))
                .build();
        var selector = MessageSelectorBuilder.fromKeyValueMap(kafkaMessageSelector).build();

        assertThatThrownBy(() -> fixture.receive(selector, testContextMock, TIMEOUT))
                // Resolving the topic is the next step, but it isn't specified
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Missing Kafka topic to receive messages from - add topic to endpoint configuration");

        assertThat(fixture.getKafkaMessageFilter())
                .isNotNull()
                .isNotEqualTo(kafkaMessageFilterMock)
                .isNotSameAs(kafkaMessageFilterMock);
    }

    private static final String TOPIC = "test-topic";

    @Test
    public void receive_waitsForMatchingRecordPublishedAfterReceiveStarted() {
        var kafkaConsumer = mock(KafkaConsumer.class);
        var futureRecord = consumerRecord(0L, Instant.now().plusSeconds(60).toEpochMilli(), "Bilbo", "future-body");
        stubConsumer(kafkaConsumer, emptyRecords(), emptyRecords(), records(futureRecord), emptyRecords());
        stubTopicResolution();

        var received = filteringConsumer(kafkaConsumer).receive("", testContextMock, 5_000L);

        assertThat(received.getPayload()).isEqualTo("future-body");
    }

    @Test
    public void receive_waitsForMatchingRecordAfterNonMatchingFutureRecords() {
        var kafkaConsumer = mock(KafkaConsumer.class);
        var futureTimestamp = Instant.now().plusSeconds(60).toEpochMilli();
        var nonMatchingRecord = consumerRecord(0L, futureTimestamp, "Other", "other-body");
        var matchingRecord = consumerRecord(1L, futureTimestamp, "Bilbo", "future-body");
        stubConsumer(kafkaConsumer, records(nonMatchingRecord), emptyRecords(), records(matchingRecord), emptyRecords());
        stubTopicResolution();

        var received = filteringConsumer(kafkaConsumer).receive("", testContextMock, 5_000L);

        assertThat(received.getPayload()).isEqualTo("future-body");
    }

    @Test
    public void receive_returnsHistoricalMatchingRecord() {
        var kafkaConsumer = mock(KafkaConsumer.class);
        var historicalRecord = consumerRecord(0L, Instant.now().minusSeconds(5).toEpochMilli(), "Bilbo", "historical-body");
        stubConsumer(kafkaConsumer, records(historicalRecord), emptyRecords());
        stubTopicResolution();

        var received = filteringConsumer(kafkaConsumer).receive("", testContextMock, 5_000L);

        assertThat(received.getPayload()).isEqualTo("historical-body");
    }

    @Test
    public void receive_failsWhenMoreThanOneHistoricalRecordMatches() {
        var kafkaConsumer = mock(KafkaConsumer.class);
        var now = Instant.now();
        var firstRecord = consumerRecord(0L, now.minusSeconds(5).toEpochMilli(), "Bilbo", "first-body");
        var secondRecord = consumerRecord(1L, now.minusSeconds(4).toEpochMilli(), "Bilbo", "second-body");
        stubConsumer(kafkaConsumer, records(firstRecord), records(secondRecord), emptyRecords());
        stubTopicResolution();

        assertThatThrownBy(() -> filteringConsumer(kafkaConsumer).receive("", testContextMock, 5_000L))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("More than one matching record found in topic " + TOPIC);
    }

    @Test
    public void receive_endsAtFirstMatchingRecordPublishedAfterReceiveStarted() {
        var kafkaConsumer = mock(KafkaConsumer.class);
        var futureTimestamp = Instant.now().plusSeconds(60).toEpochMilli();
        var firstRecord = consumerRecord(0L, futureTimestamp, "Bilbo", "first-body");
        var secondRecord = consumerRecord(1L, futureTimestamp, "Bilbo", "second-body");
        stubConsumer(kafkaConsumer, emptyRecords(), records(firstRecord), records(secondRecord), emptyRecords());
        stubTopicResolution();

        var received = filteringConsumer(kafkaConsumer).receive("", testContextMock, 5_000L);

        assertThat(received.getPayload()).isEqualTo("first-body");
    }

    @Test
    public void receive_keepsPollingUntilTimeoutWhenNoRecordMatches() {
        var kafkaConsumer = mock(KafkaConsumer.class);
        stubConsumer(kafkaConsumer, emptyRecords());
        stubTopicResolution();

        var startNanos = System.nanoTime();
        assertThatThrownBy(() -> filteringConsumer(kafkaConsumer).receive("", testContextMock, 500L))
                .isInstanceOf(MessageTimeoutException.class)
                .hasMessageStartingWith("Action timeout after 500 milliseconds");
        assertThat(Duration.ofNanos(System.nanoTime() - startNanos))
                .isGreaterThanOrEqualTo(Duration.ofMillis(400));
    }

    private KafkaMessageFilteringConsumer filteringConsumer(KafkaConsumer<Object, Object> kafkaConsumer) {
        var endpointConfiguration = new KafkaEndpointConfiguration();
        endpointConfiguration.setTopic(TOPIC);

        return KafkaMessageFilteringConsumer.builder()
                .consumer(kafkaConsumer)
                .endpointConfiguration(endpointConfiguration)
                .eventLookbackWindow(Duration.ofMinutes(1))
                .pollTimeout(Duration.ofMillis(10))
                .kafkaMessageSelector(kafkaHeaderEquals("Name", "Bilbo"))
                .build();
    }

    private void stubTopicResolution() {
        when(testContextMock.replaceDynamicContentInString(anyString()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubConsumer(KafkaConsumer<Object, Object> kafkaConsumer, ConsumerRecords<Object, Object>... polls) {
        var partition = new TopicPartition(TOPIC, 0);
        when(kafkaConsumer.subscription()).thenReturn(emptySet());
        when(kafkaConsumer.partitionsFor(TOPIC))
                .thenReturn(List.of(new PartitionInfo(TOPIC, 0, null, null, null)));
        when(kafkaConsumer.offsetsForTimes(anyMap()))
                .thenReturn(Map.of(partition, new OffsetAndTimestamp(0L, Instant.now().toEpochMilli())));

        var pollResults = new ArrayDeque<>(List.of(polls));
        when(kafkaConsumer.poll(any(Duration.class))).thenAnswer(invocation -> {
            var pollTimeout = invocation.getArgument(0, Duration.class);
            try {
                Thread.sleep(pollTimeout.toMillis());
            } catch (InterruptedException e) {
                currentThread().interrupt();
            }
            return pollResults.isEmpty() ? emptyRecords() : pollResults.removeFirst();
        });
    }

    private ConsumerRecord<Object, Object> consumerRecord(long offset, long timestamp, String name, String value) {
        var headers = new RecordHeaders();
        headers.add("Name", name.getBytes(StandardCharsets.UTF_8));

        return new ConsumerRecord<>(TOPIC, 0, offset, timestamp, TimestampType.CREATE_TIME,
                -1, -1, null, value, headers, Optional.empty());
    }

    private ConsumerRecords<Object, Object> records(ConsumerRecord<Object, Object>... records) {
        return new ConsumerRecords<>(singletonMap(new TopicPartition(TOPIC, 0), List.of(records)));
    }

    private ConsumerRecords<Object, Object> emptyRecords() {
        return new ConsumerRecords<>(Map.of());
    }
}
