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

package org.citrusframework.dsl.schema;

import org.citrusframework.agent.connector.yaml.Agent;
import org.citrusframework.camel.yaml.Camel;
import org.citrusframework.docker.yaml.Docker;
import org.citrusframework.groovy.yaml.Groovy;
import org.citrusframework.http.yaml.Http;
import org.citrusframework.jbang.yaml.JBang;
import org.citrusframework.jms.yaml.PurgeQueues;
import org.citrusframework.kafka.yaml.Kafka;
import org.citrusframework.knative.yaml.Knative;
import org.citrusframework.kubernetes.yaml.Kubernetes;
import org.citrusframework.graphql.yaml.GraphQl;
import org.citrusframework.grpc.yaml.Grpc;
import org.citrusframework.openapi.yaml.OpenApi;
import org.citrusframework.playwright.yaml.Playwright;
import org.citrusframework.selenium.yaml.Selenium;
import org.citrusframework.sql.yaml.Plsql;
import org.citrusframework.zookeeper.yaml.Zookeeper;
import org.citrusframework.springintegration.yaml.PurgeChannels;
import org.citrusframework.sql.yaml.Sql;
import org.citrusframework.testcontainers.yaml.Testcontainers;
import org.citrusframework.ws.yaml.Soap;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.yaml.actions.*;
import org.citrusframework.yaml.container.Assert;
import org.citrusframework.yaml.container.Async;
import org.citrusframework.yaml.container.Catch;
import org.citrusframework.yaml.container.Conditional;
import org.citrusframework.yaml.container.Container;
import org.citrusframework.yaml.container.DoFinally;
import org.citrusframework.yaml.container.Iterate;
import org.citrusframework.yaml.container.Parallel;
import org.citrusframework.yaml.container.Repeat;
import org.citrusframework.yaml.container.RepeatOnError;
import org.citrusframework.yaml.container.Sequential;
import org.citrusframework.yaml.container.Timer;
import org.citrusframework.yaml.container.WaitFor;

import org.citrusframework.api.yaml.SchemaType;

import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION;
import static org.citrusframework.api.yaml.SchemaProperty.Kind.CONTAINER;
import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION_GROUP;

@SchemaType(description = "Available test actions for the Citrus YAML DSL.")
public class TestActions {

    @SchemaProperty(kind = ACTION, description = "Generic test action.")
    public void setAction(Action builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Apply template test action.")
    public void setApplyTemplate(ApplyTemplate builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Delay test action.")
    public void setDelay(Delay builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Sleep test action.")
    public void setSleep(Sleep builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Ant run test action.")
    public void setAnt(AntRun builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Echo test action.")
    public void setEcho(Echo builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Print test action.")
    public void setPrint(Print builder) {
    }

    @SchemaProperty(kind = ACTION, description = "User input test action.")
    public void setInput(Input builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Java invocation test action.")
    public void setJava(Java builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Purge test action.")
    public void setPurge(PurgeEndpoint builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Start server test action.")
    public void setStart(Start builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Stop server test action.")
    public void setStop(Stop builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Stop time test action.")
    public void setStopTime(StopTime builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Stop timer test action.")
    public void setStopTimer(StopTimer builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Trace variables test action.")
    public void setTrace(TraceVariables builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Transform test action.")
    public void setTransform(Transform builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Load properties test action.")
    public void setLoad(LoadProperties builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Create variables test action.")
    public void setCreateVariables(CreateVariables builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Create endpoints test action.")
    public void setCreateEndpoint(CreateEndpointWrapper builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Send message test action.")
    public void setSend(Send builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Receive message test action.")
    public void setReceive(Receive builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Expect timeout test action.")
    public void setExpectTimeout(ExpectTimeout builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Fail test action.")
    public void setFail(Fail builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Wait for test action.")
    public void setWaitFor(WaitFor builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Assert exception test action.")
    public void setAssert(Assert builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Catch exception test action.")
    public void setCatch(Catch builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Runs test actions after the test.")
    public void setDoFinally(DoFinally builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Conditional test action.")
    public void setConditional(Conditional builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Sequential test action.")
    public void setSequential(Sequential builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Iterate test action.")
    public void setIterate(Iterate builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Parallel test action.")
    public void setParallel(Parallel builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Repeat test action.")
    public void setRepeat(Repeat builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Repeat on error test action.")
    public void setRepeatOnError(RepeatOnError builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Timer test action.")
    public void setTimer(Timer builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Async test action.")
    public void setAsync(Async builder) {
    }

    @SchemaProperty(kind = CONTAINER, description = "Custom action container test action.")
    public void setContainer(Container builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Groovy test action.", module = "citrus-groovy")
    public void setGroovy(Groovy builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Test actions related to Apache Camel.", module = "citrus-camel")
    public void setCamel(Camel builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Http related test actions.", module = "citrus-http")
    public void setHttp(Http builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Kafka related test actions.", module = "citrus-kafka")
    public void setKafka(Kafka builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "OpenAPI related test actions.", module = "citrus-openapi")
    public void setOpenapi(OpenApi builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "GraphQL related test actions.", module = "citrus-graphql")
    public void setGraphql(GraphQl builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "gRPC related test actions.", module = "citrus-grpc")
    public void setGrpc(Grpc builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "SOAP Web Services related test actions.", module = "citrus-ws")
    public void setSoap(Soap builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Agent service test actions.", module = "citrus-agent-connector")
    public void setAgent(Agent builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Kubernetes test actions.", module = "citrus-kubernetes")
    public void setKubernetes(Kubernetes builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Docker test actions.", module = "citrus-docker")
    public void setDocker(Docker builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Knative test actions.", module = "citrus-knative")
    public void setKnative(Knative builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Selenium test actions.", module = "citrus-selenium")
    public void setSelenium(Selenium builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Playwright test actions.", module = "citrus-playwright")
    public void setPlaywright(Playwright builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "ZooKeeper test actions.", module = "citrus-zookeeper")
    public void setZookeeper(Zookeeper builder) {
    }

    @SchemaProperty(kind = ACTION_GROUP, description = "Testcontainers test actions.", module = "citrus-testcontainers")
    public void setTestcontainers(Testcontainers builder) {
    }

    @SchemaProperty(kind = ACTION, description = "SQL test actions.", module = "citrus-sql")
    public void setSql(Sql builder) {
    }

    @SchemaProperty(kind = ACTION, description = "PLSQL test actions.", module = "citrus-sql")
    public void setPlsql(Plsql builder) {
    }

    @SchemaProperty(kind = ACTION, description = "JBang test actions.", module = "citrus-jbang-connector")
    public void setJbang(JBang builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Purge JMS queue test action.", module = "citrus-jms")
    public void setPurgeQueues(PurgeQueues builder) {
    }

    @SchemaProperty(kind = ACTION, description = "Purge message channel test action.", module = "citrus-spring-integration")
    public void setPurgeChannels(PurgeChannels builder) {
    }

    public static class CreateEndpointWrapper extends CreateEndpoint implements Endpoints {
    }
}
