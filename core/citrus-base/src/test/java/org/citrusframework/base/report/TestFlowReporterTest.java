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

package org.citrusframework.base.report;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.TestResult;
import org.citrusframework.CitrusSettings;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.SequenceAfterTest;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageHeaders;
import org.citrusframework.report.TestResults;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@Isolated("Sets the JVM-wide report directory and flow report history system properties and captures the shared TestFlowReporter logger")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class TestFlowReporterTest {

    @Mock
    private TestCase test;

    private final EchoAction echo = new EchoAction.Builder().build();
    private final SendMessageAction send = new SendMessageAction.Builder().build();
    private final ReceiveMessageAction receive = new ReceiveMessageAction.Builder().build();

    @Mock
    private Iterate iteration;

    @Mock
    private Sequence sequence;

    private static final String REPORT_DIRECTORY_PROPERTY = "citrus.report.directory";

    private static final String REPORT_HISTORY_PROPERTY = "citrus.test.flow.report.history";

    @Test
    public void shouldGetJsonReport() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, send);
        reporter.onTestActionFinish(test, send);

        reporter.onTestActionStart(test, receive);
        reporter.onTestActionFinish(test, receive);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              },
              {
                "name": "send",
                "path": "actions.1.send",
                "status": "SUCCESS"
              },
              {
                "name": "receive",
                "path": "actions.2.receive",
                "status": "SUCCESS"
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetJsonReportWithContainers() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        when(sequence.getName()).thenReturn("sequence");
        when(sequence.getActions()).thenReturn(List.of(send, receive));
        when(sequence.getExecutedActions()).thenReturn(List.of(send, receive));
        when(sequence.getActionIndex(send)).thenReturn(0);
        when(sequence.getActionIndex(receive)).thenReturn(1);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, sequence);
        reporter.onTestActionFinish(test, sequence);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              },
              {
                "name": "sequence",
                "path": "actions.1.sequence",
                "status": "SUCCESS",
                "actions": [
                  {
                    "name": "send",
                    "path": "actions.1.sequence.actions.0.send"
                  },
                  {
                    "name": "receive",
                    "path": "actions.1.sequence.actions.1.receive"
                  }
                ]
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetJsonReportWithFailedContainer() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.failed("fooTest", "FooTest", new CitrusRuntimeException("This went totally wrong!"));
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        when(sequence.getName()).thenReturn("sequence");
        when(sequence.getActions()).thenReturn(List.of(send, receive));
        when(sequence.getExecutedActions()).thenReturn(List.of(send, receive));
        when(sequence.getActionIndex(send)).thenReturn(0);
        when(sequence.getActionIndex(receive)).thenReturn(1);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, sequence);
        reporter.onTestActionFailed(test, sequence, new CitrusRuntimeException("This went totally wrong!"));

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "FAILURE",
              "cause": "org.citrusframework.exceptions.CitrusRuntimeException: This went totally wrong!",
              "errorMessage": "This went totally wrong!",
              "failedAction": {
                "name": "sequence",
                "path": "actions.1.sequence"
              },
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              },
              {
                "name": "sequence",
                "path": "actions.1.sequence",
                "status": "FAILURE",
                "error": "This went totally wrong!",
                "actions": [
                  {
                    "name": "send",
                    "path": "actions.1.sequence.actions.0.send"
                  },
                  {
                    "name": "receive",
                    "path": "actions.1.sequence.actions.1.receive"
                  }
                ]
              }
            ]
          }
        ]""");
    }



    @Test
    public void shouldGetJsonReportWithIterations() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        when(iteration.getName()).thenReturn("iterate");
        when(iteration.getIterations()).thenReturn(2);
        when(iteration.getActions()).thenReturn(List.of(send, receive));
        when(iteration.getExecutedActions()).thenReturn(List.of(send, receive, send, receive));
        when(iteration.getActionIndex(send)).thenReturn(0).thenReturn(3);
        when(iteration.getActionIndex(receive)).thenReturn(1).thenReturn(4);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, iteration);
        reporter.onTestActionFinish(test, iteration);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              },
              {
                "name": "iterate",
                "path": "actions.1.iterate",
                "status": "SUCCESS",
                "iterations": [
                  {
                    "name": "0",
                    "path": "actions.1.iterate",
                    "actions": [
                      {
                        "name": "send",
                        "path": "actions.1.iterate.actions.0.send"
                      },
                      {
                        "name": "receive",
                        "path": "actions.1.iterate.actions.1.receive"
                      }
                    ]
                  },
                  {
                    "name": "1",
                    "path": "actions.1.iterate",
                    "actions": [
                      {
                        "name": "send",
                        "path": "actions.1.iterate.actions.2.send"
                      },
                      {
                        "name": "receive",
                        "path": "actions.1.iterate.actions.3.receive"
                      }
                    ]
                  }
                ]
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetJsonReportWithParameters() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("foo", "bar");
        parameters.put("baz", "baz");

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest", parameters);
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "parameters": [
                {
                  "name": "foo",
                  "value": "bar"
                },
                {
                  "name": "baz",
                  "value": "baz"
                }
              ],
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetJsonReportForFailedTest() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.failed("fooTest", "FooTest", new CitrusRuntimeException("Something went completely wrong"));
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, send);
        reporter.onTestActionFinish(test, send);

        reporter.onTestActionStart(test, receive);
        reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("Something went completely wrong"));

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "FAILURE",
              "cause": "org.citrusframework.exceptions.CitrusRuntimeException: Something went completely wrong",
              "errorMessage": "Something went completely wrong",
              "failedAction": {
                "name": "receive",
                "path": "actions.2.receive"
              },
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              },
              {
                "name": "send",
                "path": "actions.1.send",
                "status": "SUCCESS"
              },
              {
                "name": "receive",
                "path": "actions.2.receive",
                "status": "FAILURE",
                "error": "Something went completely wrong"
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldWriteValidReportsForNamesAndErrorsWithQuotes() throws IOException {
        withReportDirectory("flow-report-quoted-text", reportDirectory -> {
            String testName = "row ([1] \"first, {second}\") \t\u0001";
            String error = "expected \"first name\" but was \"Hello, big {world: [1, 2]}\" in \"C:\\\"\nsecond line";
            TestResult result = TestResult.failed(testName, "FooTest", new CitrusRuntimeException(error));
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn(testName);
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(echo)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionStart(test, echo);
            reporter.onTestActionFailed(test, echo, new CitrusRuntimeException(error));
            reporter.onTestFailure(test, result.getCause());
            reporter.generate(results);

            List<Path> reportFiles = listReportFiles(reportDirectory).stream()
                    .filter(path -> path.getFileName().toString().endsWith("-flow.json"))
                    .toList();
            assertThat(reportFiles).hasSize(1);

            JsonNode fileReport = JsonMapper.shared().readTree(Files.readString(reportFiles.get(0)));
            JsonNode report = JsonMapper.shared().readTree(reporter.getJsonReport());
            for (JsonNode entry : List.of(fileReport.isArray() ? fileReport.get(0) : fileReport, report.get(0))) {
                assertThat(entry.at("/name").asString()).isEqualTo(testName);
                assertThat(entry.at("/result/name").asString()).isEqualTo(testName);
                assertThat(entry.at("/result/errorMessage").asString()).isEqualTo(error);
                assertThat(entry.at("/actions/0/error").asString()).isEqualTo(error);
            }
        });
    }

    @Test
    public void shouldGetValidJsonReportForSeveralTests() {
        TestFlowReporter reporter = new TestFlowReporter();
        reporter.getFlowReport().getOrCreateNew("firstTest");
        reporter.getFlowReport().getOrCreateNew("secondTest");
        reporter.getFlowReport().getOrCreateNew("thirdTest");

        JsonNode report = JsonMapper.shared().readTree(reporter.getJsonReport());

        assertThat(report.valueStream().map(entry -> entry.get("name").asString()))
                .containsExactlyInAnyOrder("firstTest", "secondTest", "thirdTest");
    }

    @Test
    public void shouldGetJsonReportWithFinallyActions() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onFinalActionsStart(test);

        reporter.onTestActionStart(test, send);
        reporter.onTestActionFinish(test, send);

        reporter.onTestActionStart(test, receive);
        reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("Failed to stop container"));

        reporter.onFinalActionsEnd(test);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              }
            ],
            "finally": [
              {
                "name": "send",
                "path": "finally.0.send",
                "status": "SUCCESS"
              },
              {
                "name": "receive",
                "path": "finally.1.receive",
                "status": "FAILURE",
                "error": "Failed to stop container"
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetJsonReportWithBeforeAndAfterTestActions() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        EchoAction beforeEcho = new EchoAction.Builder().build();
        EchoAction afterEcho = new EchoAction.Builder().build();
        SequenceBeforeTest beforeTest = new SequenceBeforeTest.Builder().actions(beforeEcho).build();
        SequenceAfterTest afterTest = new SequenceAfterTest.Builder().actions(afterEcho).build();
        TestContext context = createTestContext("fooTest", test);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onBeforeTestStart(test);
        reporter.onNestedActionSuccess(beforeTest, beforeEcho, context);
        reporter.onBeforeTestEnd(test);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestSuccess(test);

        reporter.onAfterTestStart(test);
        reporter.onNestedActionSuccess(afterTest, afterEcho, context);
        reporter.onAfterTestEnd(test);

        reporter.onTestEnd(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "beforeTest": [
              {
                "name": "echo",
                "path": "beforeTest.0.echo",
                "status": "SUCCESS"
              }
            ],
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              }
            ],
            "afterTest": [
              {
                "name": "echo",
                "path": "afterTest.0.echo",
                "status": "SUCCESS"
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetYamlReportWithBeforeAndAfterTestActions() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        EchoAction beforeEcho = new EchoAction.Builder().build();
        EchoAction afterEcho = new EchoAction.Builder().build();
        SequenceBeforeTest beforeTest = new SequenceBeforeTest.Builder().actions(beforeEcho).build();
        SequenceAfterTest afterTest = new SequenceAfterTest.Builder().actions(afterEcho).build();
        TestContext context = createTestContext("fooTest", test);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onBeforeTestStart(test);
        reporter.onNestedActionSuccess(beforeTest, beforeEcho, context);
        reporter.onBeforeTestEnd(test);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestSuccess(test);

        reporter.onAfterTestStart(test);
        reporter.onNestedActionSuccess(afterTest, afterEcho, context);
        reporter.onAfterTestEnd(test);

        reporter.onTestEnd(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "SUCCESS"
            duration: 2000
          beforeTest:
          - name: "echo"
            path: "beforeTest.0.echo"
            status: "SUCCESS"
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          afterTest:
          - name: "echo"
            path: "afterTest.0.echo"
            status: "SUCCESS"
        """, withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldGetJsonReportWithFailedAfterTestAction() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        EchoAction afterEcho = new EchoAction.Builder().build();
        SequenceAfterTest afterTest = new SequenceAfterTest.Builder().actions(afterEcho).build();
        TestContext context = createTestContext("fooTest", test);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestSuccess(test);

        reporter.onAfterTestStart(test);
        reporter.onNestedActionFailed(afterTest, afterEcho, context, new CitrusRuntimeException("Purge failed"));
        reporter.onAfterTestEnd(test);

        reporter.onTestEnd(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              }
            ],
            "afterTest": [
              {
                "name": "echo",
                "path": "afterTest.0.echo",
                "status": "FAILURE",
                "error": "Purge failed"
              }
            ]
          }
        ]""");
    }

    @Test
    public void shouldGetJsonReportWithFinalActionsInDefaultTestCase() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestContext context = TestContextFactory.newInstance().getObject();
        context.getTestListeners().addTestListener(reporter);
        context.getTestActionListeners().addTestActionListener(reporter);

        DefaultTestCase testCase = new DefaultTestCase();
        testCase.setName("fooTest");
        testCase.addTestAction(new EchoAction.Builder().build());
        testCase.addFinalAction(new EchoAction.Builder().build());

        testCase.execute(context);
        testCase.finish(context);

        assertThat(withoutTimes(reporter.getJsonReport()))
                .contains("\"path\": \"actions.0.echo\"")
                .contains("\"finally\": [")
                .contains("\"path\": \"finally.0.echo\"")
                .doesNotContain("-1");
    }

    @Test
    public void shouldGetJsonReportWithMessages() {
        SendMessageAction sendMock = Mockito.mock(SendMessageAction.class);
        ReceiveMessageAction receiveMock = Mockito.mock(ReceiveMessageAction.class);

        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        Message messageSent = new DefaultMessage("Hello from Citrus!").setHeader("foo", "bar");
        Message messageReceived = new DefaultMessage("Citrus rocks!").setHeader("foo", "baz");

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(sendMock)).thenReturn(1);
        when(test.getActionIndex(receiveMock)).thenReturn(2);

        when(sendMock.getName()).thenReturn("send");
        when(sendMock.getMessage()).thenReturn(Optional.of(messageSent));
        when(receiveMock.getName()).thenReturn("receive");
        when(receiveMock.getMessage()).thenReturn(Optional.of(messageReceived));

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, sendMock);
        reporter.onTestActionFinish(test, sendMock);

        reporter.onTestActionStart(test, receiveMock);
        reporter.onTestActionFinish(test, receiveMock);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        assertThat(withoutTimes(reporter.getJsonReport())).isEqualToNormalizingNewlines("""
        [
          {
            "name": "fooTest",
            "result": {
              "name": "fooTest",
              "className": "FooTest",
              "result": "SUCCESS",
              "duration": 2000
            },
            "actions": [
              {
                "name": "echo",
                "path": "actions.0.echo",
                "status": "SUCCESS"
              },
              {
                "name": "send",
                "path": "actions.1.send",
                "status": "SUCCESS",
                "message": {
                  "headers": [
                    {
                      "name": "citrus_message_id",
                      "value": "%s"
                    },
                    {
                      "name": "citrus_message_timestamp",
                      "value": "%s"
                    },
                    {
                      "name": "foo",
                      "value": "bar"
                    }
                  ],
                  "headerData": [
                  ],
                  "payload": "SGVsbG8gZnJvbSBDaXRydXMh"
                }
              },
              {
                "name": "receive",
                "path": "actions.2.receive",
                "status": "SUCCESS",
                "message": {
                  "headers": [
                    {
                      "name": "citrus_message_id",
                      "value": "%s"
                    },
                    {
                      "name": "citrus_message_timestamp",
                      "value": "%s"
                    },
                    {
                      "name": "foo",
                      "value": "baz"
                    }
                  ],
                  "headerData": [
                  ],
                  "payload": "Q2l0cnVzIHJvY2tzIQ=="
                }
              }
            ]
          }
        ]""".formatted(messageSent.getId(), messageSent.getHeader(MessageHeaders.TIMESTAMP), messageReceived.getId(), messageReceived.getHeader(MessageHeaders.TIMESTAMP)));
    }

    @Test
    public void shouldGetYamlReport() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, send);
        reporter.onTestActionFinish(test, send);

        reporter.onTestActionStart(test, receive);
        reporter.onTestActionFinish(test, receive);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "SUCCESS"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          - name: "send"
            path: "actions.1.send"
            status: "SUCCESS"
          - name: "receive"
            path: "actions.2.receive"
            status: "SUCCESS"
        """, withoutTimes(reporter.getYamlReport()));
    }
    @Test
    public void shouldGetYamlReportWithContainers() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        when(sequence.getName()).thenReturn("sequence");
        when(sequence.getActions()).thenReturn(List.of(send, receive));
        when(sequence.getExecutedActions()).thenReturn(List.of(send, receive));
        when(sequence.getActionIndex(send)).thenReturn(0);
        when(sequence.getActionIndex(receive)).thenReturn(1);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, sequence);
        reporter.onTestActionFinish(test, sequence);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "SUCCESS"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          - name: "sequence"
            path: "actions.1.sequence"
            status: "SUCCESS"
            actions:
            - name: "send"
              path: "actions.1.sequence.actions.0.send"
            - name: "receive"
              path: "actions.1.sequence.actions.1.receive"
        """, withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldGetYamlReportWithFailedContainer() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.failed("fooTest", "FooTest", new CitrusRuntimeException("This went totally wrong!"));
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        when(sequence.getName()).thenReturn("sequence");
        when(sequence.getActions()).thenReturn(List.of(send, receive));
        when(sequence.getExecutedActions()).thenReturn(List.of(send, receive));
        when(sequence.getActionIndex(send)).thenReturn(0);
        when(sequence.getActionIndex(receive)).thenReturn(1);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, sequence);
        reporter.onTestActionFailed(test, sequence, new CitrusRuntimeException("This went totally wrong!"));

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "FAILURE"
            cause: |
              org.citrusframework.exceptions.CitrusRuntimeException: This went totally wrong!
            errorMessage: |
              This went totally wrong!
            failedAction:
              name: "sequence"
              path: "actions.1.sequence"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          - name: "sequence"
            path: "actions.1.sequence"
            status: "FAILURE"
            error: |
              This went totally wrong!
            actions:
            - name: "send"
              path: "actions.1.sequence.actions.0.send"
            - name: "receive"
              path: "actions.1.sequence.actions.1.receive"
        """, withoutTimes(reporter.getYamlReport()));
    }



    @Test
    public void shouldGetYamlReportWithIterations() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        when(iteration.getName()).thenReturn("iterate");
        when(iteration.getIterations()).thenReturn(2);
        when(iteration.getActions()).thenReturn(List.of(send, receive));
        when(iteration.getExecutedActions()).thenReturn(List.of(send, receive, send, receive));
        when(iteration.getActionIndex(send)).thenReturn(0).thenReturn(3);
        when(iteration.getActionIndex(receive)).thenReturn(1).thenReturn(4);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, iteration);
        reporter.onTestActionFinish(test, iteration);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "SUCCESS"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          - name: "iterate"
            path: "actions.1.iterate"
            status: "SUCCESS"
            iterations:
            - name: "0"
              path: "actions.1.iterate"
              actions:
              - name: "send"
                path: "actions.1.iterate.actions.0.send"
              - name: "receive"
                path: "actions.1.iterate.actions.1.receive"
            - name: "1"
              path: "actions.1.iterate"
              actions:
              - name: "send"
                path: "actions.1.iterate.actions.2.send"
              - name: "receive"
                path: "actions.1.iterate.actions.3.receive"
        """, withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldGetYamlReportWithParameters() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("foo", "bar");
        parameters.put("baz", "baz");

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest", parameters);
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            parameters:
              - name: "foo"
                value: "bar"
              - name: "baz"
                value: "baz"
            result: "SUCCESS"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
        """, withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldGetYamlReportForFailedTest() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.failed("fooTest", "FooTest", new CitrusRuntimeException("Something went completely wrong"));
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(send)).thenReturn(1);
        when(test.getActionIndex(receive)).thenReturn(2);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, send);
        reporter.onTestActionFinish(test, send);

        reporter.onTestActionStart(test, receive);
        reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("Something went completely wrong"));

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "FAILURE"
            cause: |
              org.citrusframework.exceptions.CitrusRuntimeException: Something went completely wrong
            errorMessage: |
              Something went completely wrong
            failedAction:
              name: "receive"
              path: "actions.2.receive"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          - name: "send"
            path: "actions.1.send"
            status: "SUCCESS"
          - name: "receive"
            path: "actions.2.receive"
            status: "FAILURE"
            error: |
              Something went completely wrong
        """, withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldGetYamlReportWithFinallyActions() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onFinalActionsStart(test);

        reporter.onTestActionStart(test, send);
        reporter.onTestActionFinish(test, send);

        reporter.onTestActionStart(test, receive);
        reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("Failed to stop container"));

        reporter.onFinalActionsEnd(test);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "SUCCESS"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          finally:
          - name: "send"
            path: "finally.0.send"
            status: "SUCCESS"
          - name: "receive"
            path: "finally.1.receive"
            status: "FAILURE"
            error: |
              Failed to stop container
        """, withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldGetYamlReportWithMessages() {
        SendMessageAction sendMock = Mockito.mock(SendMessageAction.class);
        ReceiveMessageAction receiveMock = Mockito.mock(ReceiveMessageAction.class);

        TestFlowReporter reporter = new TestFlowReporter();
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        Message messageSent = new DefaultMessage("Hello from Citrus!").setHeader("foo", "bar");
        Message messageReceived = new DefaultMessage("Citrus rocks!").setHeader("foo", "baz");

        TestResults results = new TestResults();
        TestResult result = TestResult.success("fooTest", "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn("fooTest");
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);
        when(test.getActionIndex(sendMock)).thenReturn(1);
        when(test.getActionIndex(receiveMock)).thenReturn(2);

        when(sendMock.getName()).thenReturn("send");
        when(sendMock.getMessage()).thenReturn(Optional.of(messageSent));
        when(receiveMock.getName()).thenReturn("receive");
        when(receiveMock.getMessage()).thenReturn(Optional.of(messageReceived));

        reporter.onTestStart(test);

        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);

        reporter.onTestActionStart(test, sendMock);
        reporter.onTestActionFinish(test, sendMock);

        reporter.onTestActionStart(test, receiveMock);
        reporter.onTestActionFinish(test, receiveMock);

        reporter.onTestSuccess(test);

        reporter.generate(results);
        Assertions.assertEquals("""
        - name: "fooTest"
          result:
            name: "fooTest"
            className: "FooTest"
            result: "SUCCESS"
            duration: 2000
          actions:
          - name: "echo"
            path: "actions.0.echo"
            status: "SUCCESS"
          - name: "send"
            path: "actions.1.send"
            status: "SUCCESS"
            message:
              headers:
                - name: "citrus_message_id"
                  value: "%s"
                - name: "citrus_message_timestamp"
                  value: "%s"
                - name: "foo"
                  value: "bar"
              headerData: []
              payload: |
                Hello from Citrus!
          - name: "receive"
            path: "actions.2.receive"
            status: "SUCCESS"
            message:
              headers:
                - name: "citrus_message_id"
                  value: "%s"
                - name: "citrus_message_timestamp"
                  value: "%s"
                - name: "foo"
                  value: "baz"
              headerData: []
              payload: |
                Citrus rocks!
        """.formatted(messageSent.getId(), messageSent.getHeader(MessageHeaders.TIMESTAMP), messageReceived.getId(), messageReceived.getHeader(MessageHeaders.TIMESTAMP)), withoutTimes(reporter.getYamlReport()));
    }

    @Test
    public void shouldWriteFlowReportsWithTimestampSuffix() throws IOException {
        Path reportDirectory = prepareReportDirectory("flow-report-history");
        String previousReportDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        String previousHistory = System.getProperty(REPORT_HISTORY_PROPERTY);

        try {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
            System.clearProperty(REPORT_HISTORY_PROPERTY);

            TestFlowReporter reporter = new TestFlowReporter();
            generateReportForSuccessfulTest(reporter, "fooTest");

            List<Path> reportFiles = listReportFiles(reportDirectory);
            assertThat(reportFiles).hasSize(2);
            assertThat(reportFiles).anySatisfy(f -> assertThat(f.getFileName().toString()).matches("fooTest-flow-\\d+\\.json"));
            assertThat(reportDirectory.resolve("fooTest-flow.json")).exists();

            try (var entries = Files.list(reportDirectory)) {
                assertThat(entries.filter(Files::isDirectory).toList()).isEmpty();
            }
        } finally {
            restoreProperty(REPORT_DIRECTORY_PROPERTY, previousReportDirectory);
            restoreProperty(REPORT_HISTORY_PROPERTY, previousHistory);
        }
    }

    @Test
    public void shouldKeepFlowReportsFromEachGeneration() throws IOException {
        Path reportDirectory = prepareReportDirectory("flow-report-history-multiple-generations");
        String previousReportDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        String previousHistory = System.getProperty(REPORT_HISTORY_PROPERTY);

        try {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
            System.clearProperty(REPORT_HISTORY_PROPERTY);

            TestFlowReporter reporter = new TestFlowReporter();
            generateReportForSuccessfulTest(reporter, "fooTest");
            List<Path> reportFiles = listReportFiles(reportDirectory);
            assertThat(reportFiles).hasSize(2);

            generateReportForSuccessfulTest(reporter, "fooTest");

            List<Path> reportFilesAfterSecondGeneration = listReportFiles(reportDirectory);
            assertThat(reportFilesAfterSecondGeneration).hasSize(3);
            assertThat(reportDirectory.resolve("fooTest-flow.json")).exists();
            assertThat(reportFilesAfterSecondGeneration)
                    .anySatisfy(f -> assertThat(f.getFileName().toString()).matches("fooTest-flow-\\d+\\.json"))
                    .anySatisfy(f -> assertThat(f.getFileName().toString()).isEqualTo("fooTest-flow.json"))
                    .doesNotHaveDuplicates();
        } finally {
            restoreProperty(REPORT_DIRECTORY_PROPERTY, previousReportDirectory);
            restoreProperty(REPORT_HISTORY_PROPERTY, previousHistory);
        }
    }

    @Test
    public void shouldWriteFlowReportsWithoutTimestampWhenHistoryIsDisabled() throws IOException {
        Path reportDirectory = prepareReportDirectory("flow-report-history-disabled");
        String previousReportDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        String previousHistory = System.getProperty(REPORT_HISTORY_PROPERTY);

        try {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
            System.setProperty(REPORT_HISTORY_PROPERTY, "false");

            TestFlowReporter reporter = new TestFlowReporter();
            generateReportForSuccessfulTest(reporter, "fooTest");
            generateReportForSuccessfulTest(reporter, "fooTest");

            assertThat(reportDirectory.resolve("fooTest-flow.json")).exists();
            assertThat(listReportFiles(reportDirectory)).hasSize(1);
        } finally {
            restoreProperty(REPORT_DIRECTORY_PROPERTY, previousReportDirectory);
            restoreProperty(REPORT_HISTORY_PROPERTY, previousHistory);
        }
    }

    @Test
    public void shouldAppendSuffixWhenTimestampedReportFileExists() throws IOException {
        Path reportDirectory = prepareReportDirectory("flow-report-history-collision");
        TestFlowReporter reporter = new TestFlowReporter();
        Files.createFile(reportDirectory.resolve("fooTest-flow-2000.json"));

        assertThat(reporter.createReportFileSuffix(reportDirectory.toFile(), List.of("fooTest"), 2000L)).isEqualTo("-2000-1");
        assertThat(reporter.createReportFileSuffix(reportDirectory.toFile(), List.of("fooTest"), 2001L)).isEqualTo("-2001");
    }

    @Test
    public void shouldNotWriteFlowReportsWhenNoFlowEntriesExist() throws IOException {
        Path reportDirectory = prepareReportDirectory("flow-report-history-empty");
        String previousReportDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        String previousHistory = System.getProperty(REPORT_HISTORY_PROPERTY);

        try {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
            System.clearProperty(REPORT_HISTORY_PROPERTY);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.generate(new TestResults());

            assertThat(listReportFiles(reportDirectory)).isEmpty();
        } finally {
            restoreProperty(REPORT_DIRECTORY_PROPERTY, previousReportDirectory);
            restoreProperty(REPORT_HISTORY_PROPERTY, previousHistory);
        }
    }

    @Test
    public void shouldListStartedResourceOfAction() throws IOException {
        withReportDirectory("flow-report-resources", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.INTEGRATION, "a/b: route", "4242",
                    "exited with code 1", "Unknown component: bogus", "Caused by: Unknown component: bogus",
                    "line 1\nCaused by: Unknown component: bogus\n");
            TestAction start = new ResourceAction("run", List.of(resource));

            TestResult result = TestResult.failed("MyTest", "MyTest", "boom");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFailed(test, start, new CitrusRuntimeException("boom"));
            reporter.onTestFailure(test, new CitrusRuntimeException("boom"));
            reporter.generate(results);

            Path outputFile = reportDirectory.resolve("MyTest-integration-a_b__route.log");
            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(jsonSection(json, "integrations"))
                    .contains("\"name\": \"a/b: route\"")
                    .contains("\"path\": \"actions.0.run\"")
                    .contains("\"outputFile\": \"%s\"".formatted(outputFile.toAbsolutePath().toString().replace("\\", "\\\\")));
            assertThat(jsonSection(json, "failedAction"))
                    .contains("\"name\": \"run\"")
                    .contains("\"path\": \"actions.0.run\"");
            assertThat(outputFile).exists();
            assertThat(Files.readString(outputFile)).isEqualTo("line 1\nCaused by: Unknown component: bogus\n");
        });
    }

    @Test
    public void shouldNotWriteResourceSectionsWhenNoResourceWasStarted() throws IOException {
        withReportDirectory("flow-report-no-resources", reportDirectory -> {
            TestFlowReporter reporter = new TestFlowReporter();
            generateReportForSuccessfulTest(reporter, "fooTest");

            String json = Files.readString(reportDirectory.resolve("fooTest-flow.json"));

            assertThat(json).doesNotContain("integrations").doesNotContain("containers");
        });
    }

    @Test
    public void shouldNotWriteOutputFileWhenResourceOutputIsEmpty() throws IOException {
        withReportDirectory("flow-report-empty-output", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.INTEGRATION, "kafka", "4242", "running", null, "", "");
            TestAction start = new ResourceAction("start", List.of(resource));

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, start);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(jsonSection(json, "integrations")).contains("\"name\": \"kafka\"");
            assertThat(jsonSection(json, "integrations")).doesNotContain("outputFile");
            assertThat(listReportFiles(reportDirectory))
                    .noneMatch(path -> path.getFileName().toString().endsWith(".log"));
        });
    }

    @Test
    public void shouldWriteFirstFailedActionOnly() throws IOException {
        withReportDirectory("flow-report-first-failed-action", reportDirectory -> {
            TestAction first = new ResourceAction("first", List.of());
            TestAction second = new ResourceAction("second", List.of());

            TestResult result = TestResult.failed("MyTest", "MyTest", "boom");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(first)).thenReturn(0);
            when(test.getActionIndex(second)).thenReturn(1);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFailed(test, first, new CitrusRuntimeException("first went wrong"));
            reporter.onTestActionFailed(test, second, new CitrusRuntimeException("second went wrong"));
            reporter.onTestFailure(test, new CitrusRuntimeException("boom"));
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(jsonSection(json, "failedAction"))
                    .contains("\"name\": \"first\"")
                    .contains("\"path\": \"actions.0.first\"")
                    .doesNotContain("second");
        });
    }

    @Test
    public void shouldWriteContainerSection() throws IOException {
        withReportDirectory("flow-report-container", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.CONTAINER, "postgres", "4242", "running", null,
                    "ready", "database ready\n");
            TestAction start = new ResourceAction("run", List.of(resource));

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, start);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json).doesNotContain("\"integrations\"");
            assertThat(jsonSection(json, "containers"))
                    .contains("\"name\": \"postgres\"")
                    .contains("\"path\": \"actions.0.run\"");
            assertThat(reportDirectory.resolve("MyTest-container-postgres.log")).exists();
        });
    }

    @Test
    public void shouldListResourceOfNestedAction() throws IOException {
        withReportDirectory("flow-report-nested-resources", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.INTEGRATION, "kafka", "4242", "running", null,
                    "started", "");
            TestAction nested = new ResourceAction("run", List.of(resource));

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(sequence)).thenReturn(0);

            when(sequence.getName()).thenReturn("sequence");
            when(sequence.getActions()).thenReturn(List.of(nested));
            when(sequence.getExecutedActions()).thenReturn(List.of(nested));
            when(sequence.getActionIndex(nested)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, sequence);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(jsonSection(json, "integrations"))
                    .contains("\"name\": \"kafka\"")
                    .contains("\"path\": \"actions.0.sequence.actions.0.run\"");
        });
    }

    @Test
    public void shouldListResourceOfBeforeAndAfterTestAction() throws IOException {
        withReportDirectory("flow-report-lifecycle-resources", reportDirectory -> {
            TestResource beforeResource = resource(TestResource.Kind.CONTAINER, "before-container", "1", "running",
                    null, "started", "before output\n");
            TestResource afterResource = resource(TestResource.Kind.INTEGRATION, "after-integration", "2", "stopped",
                    null, "stopped", "after output\n");
            TestAction beforeAction = new ResourceAction("before", List.of(beforeResource));
            TestAction afterAction = new ResourceAction("after", List.of(afterResource));
            SequenceBeforeTest beforeTest = new SequenceBeforeTest.Builder().actions(beforeAction).build();
            SequenceAfterTest afterTest = new SequenceAfterTest.Builder().actions(afterAction).build();
            TestContext context = createTestContext("MyTest", test);

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onBeforeTestStart(test);
            reporter.onNestedActionSuccess(beforeTest, beforeAction, context);
            reporter.onBeforeTestEnd(test);

            reporter.onTestStart(test);
            reporter.onTestSuccess(test);

            reporter.onAfterTestStart(test);
            reporter.onNestedActionSuccess(afterTest, afterAction, context);
            reporter.onAfterTestEnd(test);

            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(jsonSection(json, "containers")).contains("\"path\": \"beforeTest.0.before\"");
            assertThat(jsonSection(json, "integrations")).contains("\"path\": \"afterTest.0.after\"");
            assertThat(reportDirectory.resolve("MyTest-container-before-container.log")).exists();
            assertThat(reportDirectory.resolve("MyTest-integration-after-integration.log")).exists();
        });
    }

    @Test
    public void shouldWriteResourceSectionsBetweenResultAndBeforeTest() throws IOException {
        withReportDirectory("flow-report-resource-sections", reportDirectory -> {
            TestResource integration = resource(TestResource.Kind.INTEGRATION, "kafka", "1", "running", null,
                    "started", "");
            TestResource container = resource(TestResource.Kind.CONTAINER, "postgres", "2", "running", null,
                    "ready", "");
            TestAction runIntegration = new ResourceAction("run-integration", List.of(integration));
            TestAction runContainer = new ResourceAction("run-container", List.of(container));
            EchoAction beforeEcho = new EchoAction.Builder().build();
            SequenceBeforeTest beforeTest = new SequenceBeforeTest.Builder().actions(beforeEcho).build();
            TestContext context = createTestContext("MyTest", test);

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(runIntegration)).thenReturn(0);
            when(test.getActionIndex(runContainer)).thenReturn(1);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onBeforeTestStart(test);
            reporter.onNestedActionSuccess(beforeTest, beforeEcho, context);
            reporter.onBeforeTestEnd(test);

            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, runIntegration);
            reporter.onTestActionFinish(test, runContainer);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json.indexOf("\"result\"")).isLessThan(json.indexOf("\"integrations\""));
            assertThat(json.indexOf("\"integrations\"")).isLessThan(json.indexOf("\"containers\""));
            assertThat(json.indexOf("\"containers\"")).isLessThan(json.indexOf("\"beforeTest\""));
        });
    }

    @Test
    public void shouldGetJsonReportIncludesResources() throws IOException {
        withReportDirectory("flow-report-json-report", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.INTEGRATION, "kafka", "4242", "running", null,
                    "started", "");
            TestAction start = new ResourceAction("start", List.of(resource));

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, start);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            assertThat(jsonSection(reporter.getJsonReport(), "integrations"))
                    .contains("\"name\": \"kafka\"")
                    .contains("\"path\": \"actions.0.start\"");
        });
    }
    @Test
    public void shouldWriteErrorOfFailedNestedAction() throws IOException {
        withReportDirectory("flow-report-nested-failure", reportDirectory -> {
            TestResult result = TestResult.failed("MyTest", "MyTest", new CitrusRuntimeException("nested went wrong"));
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(sequence)).thenReturn(0);

            when(sequence.getName()).thenReturn("sequence");
            when(sequence.getActions()).thenReturn(List.of(send, receive));
            when(sequence.getExecutedActions()).thenReturn(List.of(send, receive));
            when(sequence.getActionIndex(send)).thenReturn(0);
            when(sequence.getActionIndex(receive)).thenReturn(1);

            TestContext context = createTestContext("MyTest", test);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onNestedActionFailed(sequence, receive, context, new CitrusRuntimeException("nested went wrong"));
            reporter.onTestActionFailed(test, sequence, new CitrusRuntimeException("nested went wrong"));
            reporter.onTestFailure(test, new CitrusRuntimeException("nested went wrong"));
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(withoutTimes(json).replaceAll("\\s+", " "))
                    .contains("\"path\": \"actions.0.sequence.actions.1.receive\", \"status\": \"FAILURE\", \"error\": \"nested went wrong\"");
            assertThat(jsonSection(json, "failedAction"))
                    .contains("\"name\": \"receive\"")
                    .contains("\"path\": \"actions.0.sequence.actions.1.receive\"");
        });
    }

    @Test
    public void shouldSkipNullResourcesOfAction() throws IOException {
        withReportDirectory("flow-report-null-resources", reportDirectory -> {
            TestAction nullList = new ResourceAction("null-list", null);
            TestAction nullElement = new ResourceAction("null-element", Arrays.asList((TestResource) null));

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(nullList)).thenReturn(0);
            when(test.getActionIndex(nullElement)).thenReturn(1);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, nullList);
            reporter.onTestActionFinish(test, nullElement);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json).doesNotContain("integrations").doesNotContain("containers");
            assertThat(json)
                    .contains("\"path\": \"actions.0.null-list\"")
                    .contains("\"path\": \"actions.1.null-element\"");
        });
    }

    @Test
    public void shouldListResourceWithoutKindAsIntegration() throws IOException {
        withReportDirectory("flow-report-resource-without-kind", reportDirectory -> {
            TestResource resource = resource(null, "kafka", "4242", "running", null, "started", "");
            TestAction start = new ResourceAction("start", List.of(resource));

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, start);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json).doesNotContain("containers");
            assertThat(jsonSection(json, "integrations"))
                    .contains("\"name\": \"kafka\"")
                    .contains("\"path\": \"actions.0.start\"");
        });
    }

    @Test
    public void shouldGetYamlReportWithResourceSections() {
        TestResource integration = resource(TestResource.Kind.INTEGRATION, "kafka", "1", "running", null,
                "started", "");
        TestResource container = resource(TestResource.Kind.CONTAINER, "postgres", "2", "running", null,
                "ready", "");
        TestAction runIntegration = new ResourceAction("run-integration", List.of(integration));
        TestAction runContainer = new ResourceAction("run-container", List.of(container));

        TestResult result = TestResult.success("MyTest", "MyTest");
        TestResults results = new TestResults();
        results.addResult(result);

        when(test.getName()).thenReturn("MyTest");
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(runIntegration)).thenReturn(0);
        when(test.getActionIndex(runContainer)).thenReturn(1);

        TestFlowReporter reporter = new TestFlowReporter();
        reporter.onTestStart(test);
        reporter.onTestActionFinish(test, runIntegration);
        reporter.onTestActionFinish(test, runContainer);
        reporter.onTestSuccess(test);
        reporter.generate(results);

        assertThat(reporter.getYamlReport())
                .contains("integrations:")
                .contains("name: \"kafka\"")
                .contains("containers:")
                .contains("name: \"postgres\"");
    }

    @Test
    public void shouldWriteValidationFieldsOfFailedReceive() throws IOException {
        withReportDirectory("flow-report-validation-fields", reportDirectory -> {
            ReceiveMessageAction receiveMock = receiveActionWithValidationFields();

            TestResult result = TestResult.failed("MyTest", "MyTest", new ValidationException("Values not equal"));
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(receiveMock)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFailed(test, receiveMock, new ValidationException("Values not equal"));
            reporter.onTestFailure(test, new ValidationException("Values not equal"));
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json)
                    .contains("\"expected\": \"{\\\"a\\\":1}\"")
                    .contains("\"actual\": \"{\\\"a\\\":2}\"")
                    .contains("\"validator\": \"org.citrusframework.validation.json.JsonMessageValidator\"");
        });
    }

    @Test
    public void shouldWriteExpectedOnlyOfTimedOutReceive() throws IOException {
        withReportDirectory("flow-report-timed-out-receive", reportDirectory -> {
            ReceiveMessageAction receiveMock = Mockito.mock(ReceiveMessageAction.class);

            when(receiveMock.getName()).thenReturn("receive");
            when(receiveMock.getMessage()).thenReturn(Optional.empty());
            when(receiveMock.getControlMessage()).thenReturn(Optional.of(new DefaultMessage("{\"a\":1}")));
            when(receiveMock.getReceivedMessage()).thenReturn(Optional.empty());
            when(receiveMock.getFailedValidator()).thenReturn(Optional.empty());

            TestResult result = TestResult.failed("MyTest", "MyTest", new CitrusRuntimeException("Failed to receive message - message is not available"));
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(receiveMock)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFailed(test, receiveMock, new CitrusRuntimeException("Failed to receive message - message is not available"));
            reporter.onTestFailure(test, new CitrusRuntimeException("Failed to receive message - message is not available"));
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json)
                    .contains("\"expected\": \"{\\\"a\\\":1}\"")
                    .doesNotContain("\"actual\"")
                    .doesNotContain("\"validator\"");
        });
    }

    @Test
    public void shouldWriteValidationFieldsOfFailedNestedAction() throws IOException {
        withReportDirectory("flow-report-nested-validation-fields", reportDirectory -> {
            ReceiveMessageAction receiveMock = receiveActionWithValidationFields();

            TestResult result = TestResult.failed("MyTest", "MyTest", new ValidationException("Values not equal"));
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(sequence)).thenReturn(0);

            when(sequence.getName()).thenReturn("sequence");
            when(sequence.getActions()).thenReturn(List.of(send, receiveMock));
            when(sequence.getExecutedActions()).thenReturn(List.of(send, receiveMock));
            when(sequence.getActionIndex(send)).thenReturn(0);
            when(sequence.getActionIndex(receiveMock)).thenReturn(1);

            TestContext context = createTestContext("MyTest", test);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onNestedActionFailed(sequence, receiveMock, context, new ValidationException("Values not equal"));
            reporter.onTestActionFailed(test, sequence, new ValidationException("Values not equal"));
            reporter.onTestFailure(test, new ValidationException("Values not equal"));
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(jsonSection(json, "failedAction"))
                    .contains("\"name\": \"receive\"")
                    .contains("\"path\": \"actions.0.sequence.actions.1.receive\"");
            assertThat(json.substring(json.indexOf("\"path\": \"actions.0.sequence.actions.1.receive\"")))
                    .contains("\"error\": \"Values not equal\"")
                    .contains("\"expected\": \"{\\\"a\\\":1}\"")
                    .contains("\"actual\": \"{\\\"a\\\":2}\"")
                    .contains("\"validator\": \"org.citrusframework.validation.json.JsonMessageValidator\"");
        });
    }

    @Test
    public void shouldNotWriteValidationFieldsOfSuccessfulReceive() throws IOException {
        withReportDirectory("flow-report-successful-receive", reportDirectory -> {
            ReceiveMessageAction receiveMock = receiveActionWithValidationFields();

            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(receiveMock)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, receiveMock);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(json)
                    .doesNotContain("\"expected\"")
                    .doesNotContain("\"actual\"")
                    .doesNotContain("\"validator\"");
        });
    }

    @Test
    public void shouldKeepResourceOutputFilesDistinctWhenNamesCollide() throws IOException {
        withReportDirectory("flow-report-resource-collisions", reportDirectory -> {
            TestResource first = resource(TestResource.Kind.INTEGRATION, "kafka", "1", "running", null, "first", "first output");
            TestResource second = resource(TestResource.Kind.INTEGRATION, "kafka", "2", "running", null, "second", "second output");
            TestResource third = resource(TestResource.Kind.INTEGRATION, "a/b", "3", "running", null, "third", "third output");
            TestResource fourth = resource(TestResource.Kind.INTEGRATION, "a:b", "4", "running", null, "fourth", "fourth output");
            TestAction firstAction = new ResourceAction("start", List.of(first, third));
            TestAction secondAction = new ResourceAction("start", List.of(second, fourth));
            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);
            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(firstAction)).thenReturn(0);
            when(test.getActionIndex(secondAction)).thenReturn(1);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, firstAction);
            reporter.onTestActionFinish(test, secondAction);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            assertThat(reportDirectory.resolve("MyTest-integration-kafka.log")).hasContent("first output");
            assertThat(reportDirectory.resolve("MyTest-integration-kafka-2.log")).hasContent("second output");
            assertThat(reportDirectory.resolve("MyTest-integration-a_b.log")).hasContent("third output");
            assertThat(reportDirectory.resolve("MyTest-integration-a_b-2.log")).hasContent("fourth output");
        });
    }

    @Test
    public void shouldReadResourceStateWhenReportIsWritten() throws IOException {
        withReportDirectory("flow-report-resource-write-time", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.CONTAINER, "postgres", "1", "running", null, "before", "before output");
            TestAction start = new ResourceAction("start", List.of(resource));
            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);
            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestActionFinish(test, start);
            reporter.onTestSuccess(test);
            when(resource.getStatus()).thenReturn("stopped");
            when(resource.getOutput()).thenReturn("after output");
            reporter.generate(results);

            assertThat(reportDirectory.resolve("MyTest-container-postgres.log")).hasContent("after output");
            assertThat(Files.readString(reportDirectory.resolve("MyTest-flow.json"))).contains("\"status\": \"stopped\"");
        });
    }

    @Test
    public void shouldLogSpecificErrorWhenResourceOutputCannotBeWritten() throws IOException {
        withReportDirectory("flow-report-resource-write-error", reportDirectory -> {
            TestResource resource = resource(TestResource.Kind.INTEGRATION, "blocked", "1", "running", null, "output", "output");
            TestAction start = new ResourceAction("start", List.of(resource));
            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);
            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(start)).thenReturn(0);
            Files.createDirectory(reportDirectory.resolve("MyTest-integration-blocked.log"));

            TestFlowReporter reporter = new TestFlowReporter();
            List<String> messages = captureLoggerMessages(() -> {
                reporter.onTestStart(test);
                reporter.onTestActionFinish(test, start);
                reporter.onTestSuccess(test);
                reporter.generate(results);
            });

            assertThat(messages).anyMatch(message -> message.startsWith("Failed to write resource output file ")
                    && message.contains("MyTest-integration-blocked.log"));
        });
    }

    @Test
    public void shouldOmitNullValidationPayload() {
        ReceiveMessageAction receive = Mockito.mock(ReceiveMessageAction.class);
        when(receive.getName()).thenReturn("receive");
        when(receive.getMessage()).thenReturn(Optional.empty());
        when(receive.getControlMessage()).thenReturn(Optional.of(new DefaultMessage((Object) null)));
        when(receive.getReceivedMessage()).thenReturn(Optional.empty());
        when(receive.getFailedValidator()).thenReturn(Optional.empty());
        TestResult result = TestResult.failed("MyTest", "MyTest", "boom");
        when(test.getName()).thenReturn("MyTest");
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(receive)).thenReturn(0);

        TestFlowReporter reporter = new TestFlowReporter();
        reporter.onTestStart(test);
        reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("boom"));
        reporter.onTestFailure(test, result.getCause());

        assertThat(reporter.getJsonReport()).doesNotContain("\"expected\"");
    }

    @Test
    public void shouldKeepActionErrorWhenValidationPayloadCannotBeRead() {
        ReceiveMessageAction receive = Mockito.mock(ReceiveMessageAction.class);
        Message control = Mockito.mock(Message.class);
        when(control.getPayload()).thenReturn("unreadable");
        when(control.getPayload(String.class)).thenThrow(new CitrusRuntimeException("cannot convert"));
        when(receive.getName()).thenReturn("receive");
        when(receive.getMessage()).thenReturn(Optional.empty());
        when(receive.getControlMessage()).thenReturn(Optional.of(control));
        when(receive.getReceivedMessage()).thenReturn(Optional.empty());
        when(receive.getFailedValidator()).thenReturn(Optional.empty());
        TestResult result = TestResult.failed("MyTest", "MyTest", "boom");
        when(test.getName()).thenReturn("MyTest");
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(receive)).thenReturn(0);

        TestFlowReporter reporter = new TestFlowReporter();
        reporter.onTestStart(test);
        Assertions.assertDoesNotThrow(() -> reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("boom")));
        reporter.onTestFailure(test, result.getCause());

        assertThat(reporter.getJsonReport()).contains("\"error\": \"boom\"");
    }

    @Test
    public void shouldReadInputStreamValidationPayloadOnlyOnce() {
        Message received = new DefaultMessage(new ByteArrayInputStream("actual".getBytes()));
        ReceiveMessageAction receive = Mockito.mock(ReceiveMessageAction.class);
        when(receive.getName()).thenReturn("receive");
        when(receive.getMessage()).thenReturn(Optional.of(received));
        when(receive.getControlMessage()).thenReturn(Optional.of(new DefaultMessage("expected")));
        when(receive.getReceivedMessage()).thenReturn(Optional.of(received));
        when(receive.getFailedValidator()).thenReturn(Optional.of("validator"));
        TestResult result = TestResult.failed("MyTest", "MyTest", "boom");
        when(test.getName()).thenReturn("MyTest");
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(receive)).thenReturn(0);

        TestFlowReporter reporter = new TestFlowReporter();
        reporter.onTestStart(test);
        reporter.onTestActionFailed(test, receive, new CitrusRuntimeException("boom"));
        reporter.onTestFailure(test, result.getCause());

        assertThat(reporter.getJsonReport())
                .contains("\"actual\": \"actual\"")
                .contains("\"payload\": \"YWN0dWFs\"");
    }

    @Test
    public void shouldUseLiveReportEnabledSetting() throws IOException {
        String previous = System.getProperty("citrus.test.flow.report.enabled");
        try {
            withReportDirectory("flow-report-live-enabled", reportDirectory -> {
                System.setProperty("citrus.test.flow.report.enabled", "false");
                TestFlowReporter reporter = new TestFlowReporter();
                System.setProperty("citrus.test.flow.report.enabled", "true");

                generateReportForSuccessfulTest(reporter, "MyTest");

                assertThat(reportDirectory.resolve("MyTest-flow.json")).exists();
            });
        } finally {
            restoreProperty("citrus.test.flow.report.enabled", previous);
        }
    }

    @Test
    public void shouldSanitizeInvalidReportFileNameWithoutAbortingOtherReports() throws IOException {
        withReportDirectory("flow-report-invalid-name", reportDirectory -> {
            TestFlowReporter reporter = new TestFlowReporter();
            reporter.getFlowReport().getOrCreateNew("Broken\0Name");
            reporter.getFlowReport().getOrCreateNew("GoodTest");
            TestResults results = new TestResults();
            results.addResult(TestResult.success("Broken\0Name", "BrokenTest"));
            results.addResult(TestResult.success("GoodTest", "GoodTest"));

            Assertions.assertDoesNotThrow(() -> reporter.generate(results));

            assertThat(listReportFiles(reportDirectory)).anySatisfy(path -> assertThat(path.getFileName().toString())
                    .startsWith("Broken_Name-").endsWith("-flow.json"));
            assertThat(reportDirectory.resolve("GoodTest-flow.json")).exists();
        });
    }

    @Test
    public void shouldUseCustomReporterDirectoryForLocation() throws IOException {
        withReportDirectory("flow-report-global-directory", reportDirectory -> {
            Path custom = reportDirectory.resolve("custom");
            TestFlowReporter reporter = new TestFlowReporter();
            reporter.setReportDirectory(custom.toString());
            TestResult result = TestResult.failed("MyTest", "MyTest", new CitrusRuntimeException("boom"));
            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);

            List<String> messages = captureLoggerMessages(() -> {
                reporter.onTestStart(test);
                reporter.onTestFailure(test, result.getCause());
            });

            assertThat(messages).contains(TestFlowReportLocation.message(
                    custom.resolve("MyTest-flow.json").toAbsolutePath().toString()));
        });
    }

    @Test
    public void shouldUseSameSanitizedNameForReportAndLocation() throws IOException {
        withReportDirectory("flow-report-sanitized-location", reportDirectory -> {
            String testName = "My Test";
            TestResult result = TestResult.failed(testName, "MyTest", "boom");
            TestResults results = new TestResults();
            results.addResult(result);
            when(test.getName()).thenReturn(testName);
            when(test.getTestResult()).thenReturn(result);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onTestFailure(test, result.getCause());
            reporter.generate(results);

            List<Path> reports = listReportFiles(reportDirectory);
            assertThat(reports).hasSize(1);
            assertThat(TestFlowReportLocation.reportPath(testName, reportDirectory.toString()))
                    .contains(reports.get(0).toAbsolutePath().toString());
        });
    }

    @Test
    public void shouldKeepCollidingTestReportsAndResourceOutputsDistinct() throws IOException {
        withReportDirectory("flow-report-colliding-test-names", reportDirectory -> {
            TestFlowReporter reporter = new TestFlowReporter();
            TestResults results = new TestResults();
            TestCase first = failedTestWithResource("a/b", "first output", results);
            TestCase second = failedTestWithResource("a:b", "second output", results);

            List<String> messages = captureLoggerMessages(() -> {
                reporter.onTestStart(first);
                reporter.onTestActionFinish(first, first.getTestAction(0));
                reporter.onTestFailure(first, first.getTestResult().getCause());
                reporter.onTestStart(second);
                reporter.onTestActionFinish(second, second.getTestAction(0));
                reporter.onTestFailure(second, second.getTestResult().getCause());
                reporter.generate(results);
            });

            List<Path> reports = listReportFiles(reportDirectory).stream()
                    .filter(path -> path.getFileName().toString().startsWith("a_b"))
                    .filter(path -> path.getFileName().toString().endsWith("-flow.json"))
                    .toList();
            assertThat(reports).hasSize(2);
            Path secondReport = reports.stream()
                    .filter(path -> readString(path).contains("\"name\": \"a:b\""))
                    .findFirst()
                    .orElseThrow();
            assertThat(TestFlowReportLocation.reportPath("a:b", reportDirectory.toString()))
                    .contains(secondReport.toAbsolutePath().toString());
            assertThat(messages).contains(TestFlowReportLocation.message(secondReport.toAbsolutePath().toString()));

            List<Path> resourceOutputs = listReportFiles(reportDirectory).stream()
                    .filter(path -> path.getFileName().toString().endsWith("-container-postgres.log"))
                    .toList();
            assertThat(resourceOutputs).hasSize(2);
            assertThat(resourceOutputs).anySatisfy(path -> assertThat(path).hasContent("first output"));
            assertThat(resourceOutputs).anySatisfy(path -> assertThat(path).hasContent("second output"));
        });
    }

    private TestCase failedTestWithResource(String name, String output, TestResults results) {
        TestResult result = TestResult.failed(name, "CollidingTest", "boom");
        results.addResult(result);
        TestResource resource = resource(TestResource.Kind.CONTAINER, "postgres", name, "running", null, output, output);
        TestAction action = new ResourceAction("start", List.of(resource));
        TestCase testCase = Mockito.mock(TestCase.class);
        when(testCase.getName()).thenReturn(name);
        when(testCase.getTestResult()).thenReturn(result);
        when(testCase.getActionIndex(action)).thenReturn(0);
        when(testCase.getTestAction(0)).thenReturn(action);
        return testCase;
    }

    private static String readString(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    public void shouldLogFlowReportLocationOnTestFailure() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestResult result = TestResult.failed("MyTest", "MyTest", new CitrusRuntimeException("boom"));

        when(test.getName()).thenReturn("MyTest");
        when(test.getTestResult()).thenReturn(result);

        List<String> messages = captureLoggerMessages(() -> {
            reporter.onTestStart(test);
            reporter.onTestFailure(test, new CitrusRuntimeException("boom"));
        });

        List<String> reportLines = flowReportLines(messages, "MyTest-flow.json");
        assertThat(reportLines).hasSize(1);
        assertThat(reportLines.get(0)).endsWith("MyTest-flow.json");
    }

    @Test
    public void shouldNotFailOnTestFailureWhenReportLocationCannotBeComputed() {
        TestFlowReporter reporter = new TestFlowReporter();
        TestResult result = TestResult.failed("Broken\0Name", "BrokenTest", new CitrusRuntimeException("boom"));

        when(test.getName()).thenReturn("Broken\0Name");
        when(test.getTestResult()).thenReturn(result);

        Assertions.assertDoesNotThrow(() -> {
            reporter.onTestStart(test);
            reporter.onTestFailure(test, new CitrusRuntimeException("boom"));
        });
    }

    @Test
    public void shouldLogFlowReportLocationOfFailedResultInGenerate() throws IOException {
        withReportDirectory("flow-report-location-generate", reportDirectory -> {
            TestFlowReporter reporter = new TestFlowReporter();

            TestCase failedTest = Mockito.mock(TestCase.class);
            TestResult failedResult = TestResult.failed("MyTest", "MyTest", new CitrusRuntimeException("boom"));
            when(failedTest.getName()).thenReturn("MyTest");
            when(failedTest.getTestResult()).thenReturn(failedResult);

            TestCase successfulTest = Mockito.mock(TestCase.class);
            TestResult successfulResult = TestResult.success("OtherTest", "OtherTest");
            when(successfulTest.getName()).thenReturn("OtherTest");
            when(successfulTest.getTestResult()).thenReturn(successfulResult);

            TestResults results = new TestResults();
            results.addResult(failedResult);
            results.addResult(successfulResult);

            List<String> messages = captureLoggerMessages(() -> {
                reporter.onTestStart(failedTest);
                reporter.onTestFailure(failedTest, new CitrusRuntimeException("boom"));
                reporter.onTestStart(successfulTest);
                reporter.onTestSuccess(successfulTest);
                reporter.generate(results);
            });

            // one line when the test fails and one line when the reports are written, none for the successful test
            assertThat(flowReportLines(messages, "MyTest-flow.json"))
                    .hasSize(2)
                    .allSatisfy(line -> assertThat(line).endsWith("MyTest-flow.json"));
            assertThat(messages).noneMatch(message -> message.contains("OtherTest-flow"));
        });
    }

    /**
     * Collect the messages that the reporter logs while the given action runs.
     */
    private static List<String> captureLoggerMessages(Runnable action) {
        TestAppender appender = new TestAppender();
        Logger logger = (Logger) LogManager.getLogger(TestFlowReporter.class);
        Level previousLevel = logger.getLevel();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.INFO);

        try {
            action.run();
            return List.copyOf(appender.messages);
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }

    /**
     * The lines that name the given report file, so a line of another test cannot change the result.
     */
    private static List<String> flowReportLines(List<String> messages, String reportFileName) {
        return messages.stream()
                .filter(message -> message.startsWith(TestFlowReportLocation.MESSAGE_PREFIX))
                .filter(message -> message.endsWith(reportFileName))
                .toList();
    }

    private static ReceiveMessageAction receiveActionWithValidationFields() {
        ReceiveMessageAction receive = Mockito.mock(ReceiveMessageAction.class);
        Message control = new DefaultMessage("{\"a\":1}");
        Message received = new DefaultMessage("{\"a\":2}");

        when(receive.getName()).thenReturn("receive");
        when(receive.getMessage()).thenReturn(Optional.of(received));
        when(receive.getControlMessage()).thenReturn(Optional.of(control));
        when(receive.getReceivedMessage()).thenReturn(Optional.of(received));
        when(receive.getFailedValidator()).thenReturn(Optional.of("org.citrusframework.validation.json.JsonMessageValidator"));
        return receive;
    }

    @Test
    public void shouldKeepNestedFailureWhenAnotherTestEnds() throws IOException {
        withReportDirectory("flow-report-nested-failure-concurrent", reportDirectory -> {
            TestCase otherTest = Mockito.mock(TestCase.class);
            when(otherTest.getName()).thenReturn("OtherTest");

            TestResult result = TestResult.failed("MyTest", "MyTest", new CitrusRuntimeException("nested went wrong"));
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(sequence)).thenReturn(0);

            when(sequence.getName()).thenReturn("sequence");
            when(sequence.getActions()).thenReturn(List.of(send, receive));
            when(sequence.getExecutedActions()).thenReturn(List.of(send, receive));
            when(sequence.getActionIndex(send)).thenReturn(0);
            when(sequence.getActionIndex(receive)).thenReturn(1);

            TestContext context = createTestContext("MyTest", test);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onNestedActionFailed(sequence, receive, context, new CitrusRuntimeException("nested went wrong"));
            reporter.onTestEnd(otherTest);
            reporter.onTestActionFailed(test, sequence, new CitrusRuntimeException("nested went wrong"));
            reporter.onTestFailure(test, new CitrusRuntimeException("nested went wrong"));
            reporter.generate(results);

            String json = Files.readString(reportDirectory.resolve("MyTest-flow.json"));

            assertThat(withoutTimes(json).replaceAll("\\s+", " "))
                    .contains("\"path\": \"actions.0.sequence.actions.1.receive\", \"status\": \"FAILURE\", \"error\": \"nested went wrong\"");
            assertThat(jsonSection(json, "failedAction"))
                    .contains("\"name\": \"receive\"")
                    .contains("\"path\": \"actions.0.sequence.actions.1.receive\"");
        });
    }

    @Test
    public void shouldRecordFailedIterationOnlyOnce() throws IOException {
        withReportDirectory("flow-report-nested-failure-iterations", reportDirectory -> {
            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(iteration)).thenReturn(0);

            when(iteration.getName()).thenReturn("iterate");
            when(iteration.getIterations()).thenReturn(2);
            when(iteration.getActions()).thenReturn(List.of(send, receive));
            when(iteration.getExecutedActions()).thenReturn(List.of(send, receive, send, receive));
            when(iteration.getActionIndex(send)).thenReturn(0).thenReturn(3);
            when(iteration.getActionIndex(receive)).thenReturn(1).thenReturn(4);

            TestContext context = createTestContext("MyTest", test);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onNestedActionFailed(iteration, receive, context, new CitrusRuntimeException("iteration failed"));
            reporter.onTestActionFinish(test, iteration);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = withoutTimes(Files.readString(reportDirectory.resolve("MyTest-flow.json"))).replaceAll("\\s+", " ");

            assertThat(json)
                    .contains("\"path\": \"actions.0.iterate.actions.1.receive\", \"status\": \"FAILURE\", \"error\": \"iteration failed\"");
            assertThat(json.substring(json.indexOf("\"path\": \"actions.0.iterate.actions.3.receive\"")))
                    .doesNotContain("\"error\"");
        });
    }

    @Test
    public void shouldRecordFailureOfSecondIterationOnly() throws IOException {
        withReportDirectory("flow-report-nested-failure-second-iteration", reportDirectory -> {
            TestResult result = TestResult.success("MyTest", "MyTest");
            TestResults results = new TestResults();
            results.addResult(result);

            when(test.getName()).thenReturn("MyTest");
            when(test.getTestResult()).thenReturn(result);
            when(test.getActionIndex(iteration)).thenReturn(0);

            when(iteration.getName()).thenReturn("iterate");
            when(iteration.getIterations()).thenReturn(2);
            when(iteration.getActions()).thenReturn(List.of(send, receive));
            when(iteration.getExecutedActions()).thenReturn(List.of(send, receive, send, receive));
            when(iteration.getActionIndex(send)).thenReturn(0).thenReturn(3);
            when(iteration.getActionIndex(receive)).thenReturn(1).thenReturn(4);

            TestContext context = createTestContext("MyTest", test);

            TestFlowReporter reporter = new TestFlowReporter();
            reporter.onTestStart(test);
            reporter.onNestedActionSuccess(iteration, receive, context);
            reporter.onNestedActionFailed(iteration, receive, context, new CitrusRuntimeException("iteration failed"));
            reporter.onTestActionFinish(test, iteration);
            reporter.onTestSuccess(test);
            reporter.generate(results);

            String json = withoutTimes(Files.readString(reportDirectory.resolve("MyTest-flow.json"))).replaceAll("\\s+", " ");

            int firstIteration = json.indexOf("\"path\": \"actions.0.iterate.actions.1.receive\"");
            int secondIteration = json.indexOf("\"path\": \"actions.0.iterate.actions.3.receive\"");

            assertThat(firstIteration).isGreaterThan(-1);
            assertThat(secondIteration).isGreaterThan(firstIteration);
            assertThat(json.substring(firstIteration, secondIteration)).doesNotContain("\"error\"");
            assertThat(json.substring(secondIteration)).contains("\"error\": \"iteration failed\"");
        });
    }

    private void generateReportForSuccessfulTest(TestFlowReporter reporter, String testName) {
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setAuthor("theAuthor");
        metaInfo.setStatus(TestCaseMetaInfo.Status.FINAL);

        TestResults results = new TestResults();
        TestResult result = TestResult.success(testName, "FooTest");
        result.withDuration(Duration.ofSeconds(2));
        results.addResult(result);

        when(test.getName()).thenReturn(testName);
        when(test.getMetaInfo()).thenReturn(metaInfo);
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(echo)).thenReturn(0);

        reporter.onTestStart(test);
        reporter.onTestActionStart(test, echo);
        reporter.onTestActionFinish(test, echo);
        reporter.onTestSuccess(test);

        reporter.generate(results);
    }

    private static Path prepareReportDirectory(String name) throws IOException {
        Path reportDirectory = Path.of("target", "test-reports", name);
        deleteRecursively(reportDirectory);
        Files.createDirectories(reportDirectory);
        return reportDirectory;
    }

    private static List<Path> listReportFiles(Path reportDirectory) throws IOException {
        try (var paths = Files.list(reportDirectory)) {
            return paths.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (Files.notExists(path)) {
            return;
        }

        try (var paths = Files.walk(path)) {
            for (Path file : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    static void restoreProperty(String propertyName, String previousValue) {
        if (previousValue == null) {
            System.clearProperty(propertyName);
        } else {
            System.setProperty(propertyName, previousValue);
        }
    }

    private static TestContext createTestContext(String testName, Object testInstance) {
        TestContext context = TestContextFactory.newInstance().getObject();
        context.getVariables().put(CitrusSettings.getTestNameVariable(), testName);
        context.getVariables().put(CitrusSettings.getTestIdVariable(), testName + "@" + System.identityHashCode(testInstance));
        return context;
    }

    private void withReportDirectory(String name, ReportDirectoryCallback callback) throws IOException {
        Path reportDirectory = prepareReportDirectory(name);
        String previousReportDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        String previousHistory = System.getProperty(REPORT_HISTORY_PROPERTY);

        try {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
            System.setProperty(REPORT_HISTORY_PROPERTY, "false");
            callback.run(reportDirectory);
        } finally {
            restoreProperty(REPORT_DIRECTORY_PROPERTY, previousReportDirectory);
            restoreProperty(REPORT_HISTORY_PROPERTY, previousHistory);
        }
    }

    private static TestResource resource(TestResource.Kind kind, String name, String id, String status, String error,
            String outputTail, String output) {
        TestResource resource = Mockito.mock(TestResource.class);
        when(resource.getKind()).thenReturn(kind);
        when(resource.getName()).thenReturn(name);
        when(resource.getId()).thenReturn(id);
        when(resource.getStatus()).thenReturn(status);
        when(resource.getError()).thenReturn(error);
        when(resource.getOutputTail(Mockito.anyInt())).thenReturn(outputTail);
        when(resource.getOutput()).thenReturn(output);
        return resource;
    }

    /**
     * Text of the array or object value of the given property, up to its closing bracket.
     */
    /** Removes the start time and the duration of all steps, because they are different in each run. */
    private static String withoutTimes(String report) {
        return report.replaceAll(",?\\R *\"?startTime\"?: \"[^\"]+\",?\\R *\"?duration\"?: \\d+", "");
    }

    private static String jsonSection(String json, String property) {
        int start = json.indexOf("\"%s\"".formatted(property));
        if (start < 0) {
            return "";
        }

        int open = start;
        while (open < json.length() && json.charAt(open) != '{' && json.charAt(open) != '[') {
            open++;
        }

        if (open == json.length()) {
            return "";
        }

        char close = json.charAt(open) == '{' ? '}' : ']';
        int depth = 0;
        boolean quoted = false;
        boolean escaped = false;
        for (int i = open; i < json.length(); i++) {
            char current = json.charAt(i);
            if (quoted) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    quoted = false;
                }
                continue;
            }

            if (current == '"') {
                quoted = true;
            } else if (current == json.charAt(open)) {
                depth++;
            } else if (current == close && --depth == 0) {
                return json.substring(start, i + 1);
            }
        }
        return "";
    }

    @FunctionalInterface
    private interface ReportDirectoryCallback {
        void run(Path reportDirectory) throws IOException;
    }

    private static class TestAppender extends AbstractAppender {

        private final List<String> messages = new ArrayList<>();

        TestAppender() {
            super("flow-report-location-test", null, PatternLayout.createDefaultLayout(), false, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }
    }

    private static class ResourceAction implements TestAction, TestResourceAware {

        private final String name;
        private final List<TestResource> resources;

        private ResourceAction(String name, List<TestResource> resources) {
            this.name = name;
            this.resources = resources;
        }

        @Override
        public void execute(TestContext context) {
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public List<TestResource> getTestResources() {
            return resources;
        }
    }
}
