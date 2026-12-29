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

package org.citrusframework.camel.xml;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import org.apache.camel.model.RouteDefinition;
import org.apache.camel.spring.xml.CamelRouteContextFactoryBean;
import org.citrusframework.AbstractTestActionBuilder;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActor;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.camel.actions.*;
import org.citrusframework.camel.actions.infra.CamelRunInfraAction;
import org.citrusframework.camel.actions.infra.CamelStopInfraAction;
import org.citrusframework.camel.endpoint.KameletEndpointBuilder;
import org.citrusframework.camel.util.CamelUtils;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.StringUtils;
import org.citrusframework.xml.actions.Message;
import org.citrusframework.xml.actions.Receive;
import org.citrusframework.xml.actions.Send;

@XmlRootElement(name = "camel")
public class Camel implements TestActionBuilder<TestAction>, ReferenceResolverAware {

    private AbstractTestActionBuilder<?, ?> builder;

    private Send send;
    private Receive receive;

    private String description;
    private String actor;
    private String camelContext;

    private ReferenceResolver referenceResolver;

    @XmlElement
    public void setDescription(String value) {
        this.description = value;
    }

    @XmlAttribute(name = "actor")
    public void setActor(String actor) {
        this.actor = actor;
    }

    @XmlAttribute(name = "camel-context")
    public void setCamelContext(String camelContext) {
        this.camelContext = camelContext;
    }

    @XmlElement(name = "control-bus")
    public void setControlBus(ControlBus controlBus) {
        CamelControlBusAction.Builder builder = new CamelControlBusAction.Builder()
                .result(controlBus.getResult());

        if (controlBus.route != null) {
            builder.route(controlBus.getRoute().getId(), controlBus.getRoute().getAction());
        }

        if (controlBus.language != null) {
            builder.language(controlBus.getLanguage().getType(), controlBus.getLanguage().getExpression());
        }

        this.builder = builder;
    }

    @XmlElement(name = "create-component")
    public void setCreateComponent(Component component) {
        CreateCamelComponentAction.Builder builder = new CreateCamelComponentAction.Builder();

        builder.componentName(component.getName());

        if (StringUtils.hasText(component.getScript())) {
            builder.component(component.getScript());
        }

        if (StringUtils.hasText(component.getFile())) {
            builder.component(Resources.create(component.getFile()));
        }

        this.builder = builder;
    }

    @XmlElement(name = "create-context")
    public void setCreateContext(CamelContext createContext) {
        CreateCamelContextAction.Builder builder = new CreateCamelContextAction.Builder();

        builder.autoStart(createContext.isAutoStart());
        builder.contextName(createContext.getName());

        this.builder = builder;
    }

    @XmlElement(name = "start-context")
    public void setStartContext(CamelContext startContext) {
        StartCamelContextAction.Builder builder = new StartCamelContextAction.Builder();
        builder.contextName(startContext.getName());

        this.builder = builder;
    }

    @XmlElement(name = "stop-context")
    public void setStopContext(CamelContext stopContext) {
        StopCamelContextAction.Builder builder = new StopCamelContextAction.Builder();
        builder.contextName(stopContext.getName());

        if (Boolean.TRUE.equals(stopContext.isImmediate())) {
            builder.immediate();
        } else if (stopContext.getTimeout() != null) {
            builder.timeout(stopContext.getTimeout());
        }

        this.builder = builder;
    }

    @XmlElement(name = "create-routes")
    public void setCreateRoutes(CreateRoutes createRoutes) {
        CreateCamelRouteAction.Builder builder = new CreateCamelRouteAction.Builder();

        if (createRoutes.routeSpec != null) {
            try {
                CamelRouteContextFactoryBean factoryBean = (CamelRouteContextFactoryBean) CamelUtils.getJaxbContext().createUnmarshaller().unmarshal(createRoutes.routeSpec);
                builder.routes(factoryBean.getRoutes());
            } catch (JAXBException | ClassCastException e) {
                try {
                    RouteDefinition rd = (RouteDefinition) CamelUtils.getJaxbContext().createUnmarshaller().unmarshal(createRoutes.routeSpec);
                    builder.route(rd);
                } catch (JAXBException | ClassCastException ex) {
                    throw new CitrusRuntimeException("Failed to parse routes from given route specification", ex);
                }
            }
        }

        if (createRoutes.route != null) {
            if (StringUtils.hasText(createRoutes.getRoute().getId())) {
                builder.routeId(createRoutes.getRoute().getId());
            }

            if (StringUtils.hasText(createRoutes.getRoute().getFile())) {
                builder.route(Resources.create(createRoutes.getRoute().getFile()));
            } else if (StringUtils.hasText(createRoutes.getRoute().getRoute())) {
                builder.route(createRoutes.getRoute().getRoute().trim());
            }
        }

        this.builder = builder;
    }

    @XmlElement(name = "infra")
    public void setInfra(Infra infra) {
        if (infra.getRun() != null) {
            CamelRunInfraAction.Builder builder = new CamelRunInfraAction.Builder()
                    .service(infra.getRun().getService())
                    .implementation(infra.getRun().getImplementation())
                    .port(infra.getRun().getPort())
                    .fixedPort(infra.getRun().isFixedPort())
                    .reuse(infra.getRun().isReuse());

            builder.autoRemove(infra.getRun().isAutoRemove());
            builder.dumpServiceOutput(infra.getRun().isDumpServiceOutput());

            this.builder = builder;
        } else if (infra.getStop() != null) {
            CamelStopInfraAction.Builder builder = new CamelStopInfraAction.Builder()
                    .service(infra.getStop().getService())
                    .implementation(infra.getStop().getImplementation());
            this.builder = builder;
        }
    }

    @XmlElement(name = "jbang")
    public void setJBang(Cli cli) {
        setCli(cli);
    }

    @XmlElement(name = "cli")
    public void setCli(Cli cli) {
        if (cli.getRun() != null) {
            CamelRunIntegrationAction.Builder builder = new CamelRunIntegrationAction.Builder();

            if (cli.getRun().getIntegration().getName() != null) {
                builder.integrationName(cli.getRun().getIntegration().getName());
            }

            if (cli.getRun().getIntegration().getSource() != null) {
                builder.integration(cli.getRun().getIntegration().getSource());
            }

            builder.autoRemove(cli.getRun().isAutoRemove());
            builder.waitForRunningState(cli.getRun().isWaitForRunningState());
            builder.dumpIntegrationOutput(cli.getRun().isDumpIntegrationOutput());
            builder.autoSetProperties(cli.getRun().isAutoSetProperties());
            builder.skipPlugins(cli.getRun().isSkipPlugins());

            if (cli.getRun().getIntegration().getPort() != null) {
                builder.port(cli.getRun().getIntegration().getPort());
            }

            if (cli.getRun().getArgLine() != null) {
                builder.withArgs(cli.getRun().getArgLine().split(" "));
            }

            if (cli.getRun().getArgs() != null) {
                builder.withArgs(cli.getRun().getArgs().getArgs().toArray(String[]::new));
            }

            if (cli.getRun().getStub() != null) {
                builder.stub(cli.getRun().getStub().split(" "));
            }

            if (cli.getRun().getStubs() != null) {
                builder.stub(cli.getRun().getStubs().getStubs().toArray(String[]::new));
            }

            if (cli.getRun().getResources() != null) {
                cli.getRun().getResources().getResources().forEach(builder::addResource);
            }

            if (cli.getRun().getIntegration().getFile() != null) {
                builder.integration(Resources.create(cli.getRun().getIntegration().getFile()));
            }

            if (cli.getRun().getIntegration().getSystemProperties() != null) {
                if (cli.getRun().getIntegration().getSystemProperties().getFile() != null) {
                    builder.withSystemProperties(Resources.create(
                            cli.getRun().getIntegration().getSystemProperties().getFile()));
                }

                cli.getRun().getIntegration().getSystemProperties()
                        .getProperties()
                        .forEach(property -> builder.withSystemProperty(property.getName(), property.getValue()));
            }

            if (cli.getRun().getIntegration().getEnvironment() != null) {
                if (cli.getRun().getIntegration().getEnvironment().getFile() != null) {
                    builder.withEnvs(Resources.create(
                            cli.getRun().getIntegration().getEnvironment().getFile()));
                }

                cli.getRun().getIntegration().getEnvironment()
                        .getVariables()
                        .forEach(variable -> builder.withEnv(variable.getName(), variable.getValue()));
            }

            this.builder = builder;
        } else if (cli.getStop() != null) {
            CamelStopIntegrationAction.Builder builder = new CamelStopIntegrationAction.Builder()
                    .integrationName(cli.getStop().getIntegration())
                    .waitForStoppedState(cli.getStop().isWaitForStoppedState());
            this.builder = builder;
        }  else if (cli.getCustom() != null) {
            CamelCustomizedRunIntegrationAction.Builder builder = new CamelCustomizedRunIntegrationAction.Builder()
                    .commands(cli.getCustom().getCommands().toArray(new String[0]));

            if (cli.getCustom().getCommandLine() != null) {
                builder.commands(cli.getCustom().getCommandLine().split(" "));
            }

            builder.workDir(cli.getCustom().getWorkDir());
            if (cli.getCustom().getProcessName() != null) {
                builder.processName(cli.getCustom().getProcessName());
            }

            builder.autoRemove(cli.getCustom().isAutoRemove());
            builder.waitForRunningState(cli.getCustom().isWaitForRunningState());
            builder.dumpIntegrationOutput(cli.getCustom().isDumpIntegrationOutput());

            if (cli.getCustom().getArgLine() != null) {
                builder.withArgs(cli.getCustom().getArgLine().split(" "));
            }

            if (cli.getCustom().getArgs() != null) {
                builder.withArgs(cli.getCustom().getArgs().getArgs().toArray(String[]::new));
            }

            if (cli.getCustom().getResources() != null) {
                cli.getCustom().getResources().getResources().forEach(builder::addResource);
            }

            if (cli.getCustom().getIntegration().getFile() != null) {
                builder.addResource(cli.getCustom().getIntegration().getFile());
            }

            if (cli.getCustom().getIntegration().getSystemProperties() != null) {
                if (cli.getCustom().getIntegration().getSystemProperties().getFile() != null) {
                    builder.withSystemProperties(Resources.create(
                            cli.getCustom().getIntegration().getSystemProperties().getFile()));
                }

                cli.getCustom().getIntegration().getSystemProperties()
                        .getProperties()
                        .forEach(property -> builder.withSystemProperty(property.getName(), property.getValue()));
            }

            if (cli.getCustom().getIntegration().getEnvironment() != null) {
                if (cli.getCustom().getIntegration().getEnvironment().getFile() != null) {
                    builder.withEnvs(Resources.create(
                            cli.getCustom().getIntegration().getEnvironment().getFile()));
                }

                cli.getCustom().getIntegration().getEnvironment()
                        .getVariables()
                        .forEach(variable -> builder.withEnv(variable.getName(), variable.getValue()));
            }

            this.builder = builder;
        } else if (cli.getVerify() != null) {
            CamelVerifyIntegrationAction.Builder builder = new CamelVerifyIntegrationAction.Builder()
                    .integrationName(cli.getVerify().getIntegration())
                    .isInPhase(cli.getVerify().getPhase())
                    .stopOnErrorStatus(cli.getVerify().isStopOnErrorStatus())
                    .printLogs(cli.getVerify().isPrintLogs())
                    .maxAttempts(cli.getVerify().getMaxAttempts())
                    .delayBetweenAttempts(cli.getVerify().getDelayBetweenAttempts());

            if (cli.getVerify().getLogMessage() != null) {
                builder.waitForLogMessage(cli.getVerify().getLogMessage());
            }

            builder.camelVersion(cli.getCamelVersion());
            builder.kameletsVersion(cli.getKameletsVersion());

            this.builder = builder;
        } else if (cli.getPlugin() != null) {
            if (cli.getPlugin().getAdd() != null) {
                AddCamelPluginAction.Builder builder = new AddCamelPluginAction.Builder();
                builder.pluginName(cli.getPlugin().getAdd().getName());
                if (cli.getPlugin().getAdd().getArgLine() != null) {
                    builder.withArgs(cli.getPlugin().getAdd().getArgLine().split(" "));
                }
                builder.autoRemove(cli.getPlugin().getAdd().isAutoRemove());
                this.builder = builder;
            } else if (cli.getPlugin().getDelete() != null) {
                DeleteCamelPluginAction.Builder builder = new DeleteCamelPluginAction.Builder();
                builder.pluginName(cli.getPlugin().getDelete().getName());
                this.builder = builder;
            }
        } else if (cli.getCmd() != null) {
            if (cli.getCmd().getSend() != null) {
                CamelCmdSendAction.Builder builder = new CamelCmdSendAction.Builder();
                builder.integration(cli.getCmd().getSend().getIntegration());

                builder.timeout(cli.getCmd().getSend().getTimeout());

                if (cli.getCmd().getSend().getHeaders() != null) {
                    for (Cli.Cmd.Send.Headers.Header header : cli.getCmd().getSend().getHeaders().getHeaders()) {
                        builder.header(header.getName(), header.getValue());
                    }
                }

                if (cli.getCmd().getSend().getBody() != null) {
                    if (cli.getCmd().getSend().getBody().getData() != null) {
                        builder.body(cli.getCmd().getSend().getBody().getData());
                    } else if (cli.getCmd().getSend().getBody().getFile() != null) {
                        builder.body("file:" + cli.getCmd().getSend().getBody().getFile());
                    }
                }

                if (cli.getCmd().getSend().getInfra() != null) {
                    builder.infra(cli.getCmd().getSend().getInfra());
                }

                if (cli.getCmd().getSend().getEndpoint() != null) {
                    builder.endpoint(cli.getCmd().getSend().getEndpoint());
                }

                if (cli.getCmd().getSend().getUri() != null) {
                    builder.endpointUri(cli.getCmd().getSend().getUri());
                }

                if (cli.getCmd().getSend().getArgLine() != null) {
                    builder.withArgs(cli.getCmd().getSend().getArgLine().split(" "));
                }

                builder.reply(cli.getCmd().getSend().isReply());

                if (cli.getCmd().getSend().getSaveReply() != null) {
                    builder.saveReply(cli.getCmd().getSend().getSaveReply());
                }

                if (cli.getCmd().getSend().getExpect() != null) {
                    Cli.Cmd.Send.Body expected = cli.getCmd().getSend().getExpect().getBody();
                    if (expected != null && expected.getData() != null) {
                        builder.verifyReply(expected.getData());
                    } else if (expected != null && expected.getFile() != null) {
                        builder.verifyReply(Resources.create(expected.getFile()));
                    } else {
                        throw new CitrusRuntimeException("Missing expected reply body for Camel CLI send command - please set body data or file");
                    }
                }

                this.builder = builder;
            } else if (cli.getCmd().getReceive() != null) {
                CamelCmdReceiveAction.Builder builder = new CamelCmdReceiveAction.Builder();
                builder.integration(cli.getCmd().getReceive().getIntegration());

                if (cli.getCmd().getReceive().getEndpoint() != null) {
                    builder.endpoint(cli.getCmd().getReceive().getEndpoint());
                }

                if (cli.getCmd().getReceive().getUri() != null) {
                    builder.endpointUri(cli.getCmd().getReceive().getUri());
                }

                if (cli.getCmd().getReceive().getArgLine() != null) {
                    builder.withArgs(cli.getCmd().getReceive().getArgLine().split(" "));
                }

                if (cli.getCmd().getReceive().getGrep() != null) {
                    builder.grep(cli.getCmd().getReceive().getGrep());
                }

                builder.loggingColor(cli.getCmd().getReceive().isLoggingColor());

                builder.jsonOutput(cli.getCmd().getReceive().isJsonOutput());

                if (cli.getCmd().getReceive().getSince() != null) {
                    builder.since(cli.getCmd().getReceive().getSince());
                }

                builder.tail(cli.getCmd().getReceive().getTail());

                builder.maxAttempts(cli.getCmd().getReceive().getMaxAttempts());
                builder.delayBetweenAttempts(cli.getCmd().getReceive().getDelayBetweenAttempts());

                this.builder = builder;
            }
        } else if (cli.getKubernetes() != null) {
            if (cli.getKubernetes().getRun() != null) {
                CamelKubernetesRunIntegrationAction.Builder builder = new CamelKubernetesRunIntegrationAction.Builder();

                Cli.Kubernetes.Run run = cli.getKubernetes().getRun();

                if (run.getIntegration().getName() != null) {
                    builder.integrationName(run.getIntegration().getName());
                }
                if (run.getIntegration().getSource() != null) {
                    builder.integration(run.getIntegration().getSource());
                }
                if (run.getIntegration().getFile() != null) {
                    builder.integration(Resources.create(run.getIntegration().getFile()));
                }
                if (run.getRuntime() != null) {
                    builder.runtime(run.getRuntime());
                }
                if (run.getImageBuilder() != null) {
                    builder.imageBuilder(run.getImageBuilder());
                }
                if (run.getImageRegistry() != null) {
                    builder.imageRegistry(run.getImageRegistry());
                }
                if (run.getClusterType() != null) {
                    builder.clusterType(run.getClusterType());
                }
                if (run.getBuildProperties() != null) {
                    run.getBuildProperties()
                            .getProperties()
                            .forEach(property -> builder.withBuildProperties(property.getName() + "=\"" + property.getValue() + "\""));
                }
                if (run.getProperties() != null) {
                    run.getProperties()
                            .getProperties()
                            .forEach(property -> builder.withProperties(property.getName() + "=\"" + property.getValue() + "\""));
                }
                if (run.getTraits() != null) {
                    run.getTraits()
                            .getTraits()
                            .forEach(trait -> builder.withTrait(trait.getName() + "=\"" + trait.getValue() + "\""));
                }
                if (run.getArgs() != null) {
                    builder.withArgs(run.getArgs().getArgs().toArray(String[]::new));
                }
                if (run.getArgLine() != null) {
                    builder.withArgs(run.getArgLine().split(" "));
                }

                builder.verbose(run.isVerbose());

                builder.autoRemove(run.isAutoRemove());

                builder.waitForRunningState(run.isWaitForRunningState());

                this.builder = builder;
            } else if (cli.getKubernetes().getVerify() != null) {
                CamelKubernetesVerifyIntegrationAction.Builder builder = new CamelKubernetesVerifyIntegrationAction.Builder();

                builder.integration(cli.getKubernetes().getVerify().getIntegration())
                        .label(cli.getKubernetes().getVerify().getLabel())
                        .namespace(cli.getKubernetes().getVerify().getNamespace())
                        .printLogs(cli.getKubernetes().getVerify().isPrintLogs())
                        .maxAttempts(cli.getKubernetes().getVerify().getMaxAttempts())
                        .delayBetweenAttempts(cli.getKubernetes().getVerify().getDelayBetweenAttempts());
                if (cli.getKubernetes().getVerify().getLogMessage() != null) {
                    builder.waitForLogMessage(cli.getKubernetes().getVerify().getLogMessage());
                }
                if (cli.getKubernetes().getVerify().getArgs() != null) {
                    builder.withArgs(cli.getKubernetes().getVerify().getArgs().getArgs().toArray(String[]::new));
                }
                this.builder = builder;
            } else if (cli.getKubernetes().getDelete() != null) {
                CamelKubernetesDeleteIntegrationAction.Builder builder = new CamelKubernetesDeleteIntegrationAction.Builder();

                if (cli.getKubernetes().getDelete().getIntegration() != null) {
                    if (cli.getKubernetes().getDelete().getIntegration().getFile() != null) {
                        builder.integration(Resources.create(cli.getKubernetes().getDelete().getIntegration().getFile()));
                    }
                    if (cli.getKubernetes().getDelete().getIntegration().getName() != null) {
                        builder.integration(cli.getKubernetes().getDelete().getIntegration().getName());
                    }
                }
                builder.clusterType(cli.getKubernetes().getDelete().getClusterType())
                        .namespace(cli.getKubernetes().getDelete().getNamespace())
                        .workingDir(cli.getKubernetes().getDelete().getWorkingDir());
                this.builder = builder;
            }
        } else if (cli.getWatch() != null) {
            CamelWatchIntegrationAction.Builder builder = new CamelWatchIntegrationAction.Builder()
                    .integrationName(cli.getWatch().getIntegration())
                    .autoRemove(cli.getWatch().isAutoRemove());
            this.builder = builder;
        } else if (cli.getUnwatch() != null) {
            CamelUnwatchIntegrationAction.Builder builder = new CamelUnwatchIntegrationAction.Builder();
            if (cli.getUnwatch().getIntegration() != null) {
                builder.integrationName(cli.getUnwatch().getIntegration());
            }
            this.builder = builder;
        }

        if (this.builder instanceof AbstractCamelCliAction.Builder<?, ?> camelBuilder) {
            if (cli.getCamelVersion() != null) {
                camelBuilder.camelVersion(cli.getCamelVersion());
            }

            if (cli.getKameletsVersion() != null) {
                camelBuilder.kameletsVersion(cli.getKameletsVersion());
            }
        }
    }

    @XmlElement(name = "send")
    public void setSend(ExchangeSend exchangeSend) {
        SendMessageAction.Builder sendBuilder = new SendMessageAction.Builder();
        configureExchangeEndpoint(sendBuilder, exchangeSend.getEndpoint(), exchangeSend.getKamelet());

        Send send = new Send(sendBuilder) {
            @Override
            protected SendMessageAction doBuild() {
                return null;
            }
        };
        if (exchangeSend.getMessage() != null) {
            send.setMessage(exchangeSend.getMessage());
        }
        if (exchangeSend.isFork() != null) {
            send.setFork(exchangeSend.isFork());
        }
        if (exchangeSend.getExtract() != null) {
            send.setExtract(exchangeSend.getExtract());
        }

        this.send = send;
        this.builder = sendBuilder;
    }

    @XmlElement(name = "receive")
    public void setReceive(ExchangeReceive exchangeReceive) {
        ReceiveMessageAction.Builder receiveBuilder = new ReceiveMessageAction.Builder();
        configureExchangeEndpoint(receiveBuilder, exchangeReceive.getEndpoint(), exchangeReceive.getKamelet());

        Receive receive = receive(receiveBuilder, exchangeReceive);

        this.receive = receive;
        this.builder = receiveBuilder;
    }

    private static Receive receive(ReceiveMessageAction.ReceiveMessageActionBuilder<?, ?, ?> receiveBuilder, ExchangeReceive element) {
        Receive receive = new Receive(receiveBuilder) {
            @Override
            protected ReceiveMessageAction doBuild() {
                return null;
            }
        };

        if (element.getMessage() != null) {
            receive.setMessage(element.getMessage());
        }
        if (element.getTimeout() != null) {
            receive.setTimeout(element.getTimeout());
        }
        if (element.getSelector() != null) {
            receive.setSelector(element.getSelector());
        }
        receive.setSelect(element.getSelect());
        receive.setValidator(element.getValidator());
        receive.setValidators(element.getValidators());
        receive.setHeaderValidator(element.getHeaderValidator());
        receive.setHeaderValidators(element.getHeaderValidators());
        element.getValidates().forEach(receive.getValidates()::add);
        if (element.getExtract() != null) {
            receive.setExtract(element.getExtract());
        }

        return receive;
    }

    private void configureExchangeEndpoint(
            org.citrusframework.base.message.builder.MessageBuilderSupport.MessageActionBuilder<?, ?, ?> builder,
            String endpoint, ExchangeKamelet kamelet) {
        if (kamelet != null) {
            KameletEndpointBuilder kameletBuilder = new KameletEndpointBuilder(kamelet.getName());
            if (kamelet.getParameters() != null) {
                for (ExchangeKamelet.Parameter param : kamelet.getParameters()) {
                    kameletBuilder.parameter(param.getName(), param.getValue());
                }
            }
            kameletBuilder.validate();
            builder.endpoint("camel:" + kameletBuilder.buildKameletUri());
        } else if (endpoint != null) {
            if (endpoint.startsWith("camel:")) {
                builder.endpoint(endpoint);
            } else {
                builder.endpoint("camel:" + endpoint);
            }
        }
    }

    @XmlElement(name = "start-routes")
    public void setStartRoutes(Routes startRoutes) {
        StartCamelRouteAction.Builder builder = new StartCamelRouteAction.Builder();

        builder.routeIds(startRoutes.getRoutes().stream().map(Route::getId).collect(Collectors.toList()));

        this.builder = builder;
    }

    @XmlElement(name = "stop-routes")
    public void setStopRoutes(Routes stopRoutes) {
        StopCamelRouteAction.Builder builder = new StopCamelRouteAction.Builder();

        builder.routeIds(stopRoutes.getRoutes().stream().map(Route::getId).collect(Collectors.toList()));

        this.builder = builder;
    }

    @XmlElement(name = "verify-route")
    public void setVerifyRoute(VerifyRoute verifyRoute) {
        CamelVerifyRouteAction.Builder builder = new CamelVerifyRouteAction.Builder()
                .route(verifyRoute.getRoute());

        if (verifyRoute.getStatus() != null) {
            builder.status(verifyRoute.getStatus());
        }

        this.builder = builder;
    }

    @XmlElement(name = "verify-route-stats")
    public void setVerifyRouteStats(VerifyRouteStats verifyRouteStats) {
        CamelVerifyRouteStatsAction.Builder builder = new CamelVerifyRouteStatsAction.Builder()
                .route(verifyRouteStats.getRoute());

        if (verifyRouteStats.getCompleted() != null) {
            builder.completed(verifyRouteStats.getCompleted());
        }

        if (verifyRouteStats.getFailed() != null) {
            builder.failed(verifyRouteStats.getFailed());
        }

        if (verifyRouteStats.getStats() != null) {
            builder.stats(verifyRouteStats.getStats());
        }

        this.builder = builder;
    }

    @XmlElement(name = "reset-route-stats")
    public void setResetRouteStats(ResetRouteStats resetRouteStats) {
        CamelResetRouteStatsAction.Builder builder = new CamelResetRouteStatsAction.Builder()
                .route(resetRouteStats.getRoute());

        this.builder = builder;
    }

    @XmlElement(name = "remove-routes")
    public void setRemoveRoutes(Routes removeRoutes) {
        RemoveCamelRouteAction.Builder builder = new RemoveCamelRouteAction.Builder();

        builder.routeIds(removeRoutes.getRoutes().stream().map(Route::getId).collect(Collectors.toList()));

        this.builder = builder;
    }

    @Override
    public TestAction build() {
        if (builder == null) {
            throw new CitrusRuntimeException("Missing Camel action - please provide proper action details");
        }

        if (send != null) {
            send.setReferenceResolver(referenceResolver);
            send.setActor(actor);
            send.build();
        }

        if (receive != null) {
            receive.setReferenceResolver(referenceResolver);
            receive.setActor(actor);
            receive.build();
        }

        if (builder instanceof ReferenceResolverAware referenceResolverAware) {
            referenceResolverAware.setReferenceResolver(referenceResolver);
        }

        builder.description(description);

        if (referenceResolver != null) {
            if (actor != null) {
                builder.actor(referenceResolver.resolve(actor, TestActor.class));
            }

            if (camelContext != null && builder instanceof AbstractCamelAction.Builder<?, ?> camelActionBuilder) {
                camelActionBuilder.context(referenceResolver.resolve(camelContext, org.apache.camel.CamelContext.class));
            }
        }

        return builder.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "kamelet",
            "message",
            "extract"
    })
    public static class ExchangeSend {

        @XmlAttribute
        private String endpoint;
        @XmlElement(name = "kamelet")
        private ExchangeKamelet kamelet;
        @XmlElement(name = "message")
        private Message message;
        @XmlElement(name = "extract")
        private Message.Extract extract;
        @XmlAttribute
        private Boolean fork;

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public ExchangeKamelet getKamelet() {
            return kamelet;
        }

        public void setKamelet(ExchangeKamelet kamelet) {
            this.kamelet = kamelet;
        }

        public Message getMessage() {
            return message;
        }

        public void setMessage(Message message) {
            this.message = message;
        }

        public Message.Extract getExtract() {
            return extract;
        }

        public void setExtract(Message.Extract extract) {
            this.extract = extract;
        }

        public Boolean isFork() {
            return fork;
        }

        public void setFork(Boolean fork) {
            this.fork = fork;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "selector",
            "kamelet",
            "message",
            "validates",
            "extract"
    })
    public static class ExchangeReceive {

        @XmlAttribute
        private String endpoint;
        @XmlElement(name = "kamelet")
        private ExchangeKamelet kamelet;
        @XmlElement(name = "selector")
        private Receive.Selector selector;
        @XmlElement(name = "message")
        private Message message;
        @XmlElement(name = "validate")
        private List<Receive.Validate> validates;
        @XmlElement(name = "extract")
        private Message.Extract extract;
        @XmlAttribute
        private Integer timeout;
        @XmlAttribute
        private String select;
        @XmlAttribute
        private String validator;
        @XmlAttribute
        private String validators;
        @XmlAttribute(name = "header-validator")
        private String headerValidator;
        @XmlAttribute(name = "header-validators")
        private String headerValidators;

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public ExchangeKamelet getKamelet() {
            return kamelet;
        }

        public void setKamelet(ExchangeKamelet kamelet) {
            this.kamelet = kamelet;
        }

        public Receive.Selector getSelector() {
            return selector;
        }

        public void setSelector(Receive.Selector selector) {
            this.selector = selector;
        }

        public Message getMessage() {
            return message;
        }

        public void setMessage(Message message) {
            this.message = message;
        }

        public List<Receive.Validate> getValidates() {
            if (validates == null) {
                validates = new ArrayList<>();
            }
            return validates;
        }

        public void setValidates(List<Receive.Validate> validates) {
            this.validates = validates;
        }

        public Message.Extract getExtract() {
            return extract;
        }

        public void setExtract(Message.Extract extract) {
            this.extract = extract;
        }

        public Integer getTimeout() {
            return timeout;
        }

        public void setTimeout(Integer timeout) {
            this.timeout = timeout;
        }

        public String getSelect() {
            return select;
        }

        public void setSelect(String select) {
            this.select = select;
        }

        public String getValidator() {
            return validator;
        }

        public void setValidator(String validator) {
            this.validator = validator;
        }

        public String getValidators() {
            return validators;
        }

        public void setValidators(String validators) {
            this.validators = validators;
        }

        public String getHeaderValidator() {
            return headerValidator;
        }

        public void setHeaderValidator(String headerValidator) {
            this.headerValidator = headerValidator;
        }

        public String getHeaderValidators() {
            return headerValidators;
        }

        public void setHeaderValidators(String headerValidators) {
            this.headerValidators = headerValidators;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "parameters"
    })
    public static class ExchangeKamelet {

        @XmlAttribute(required = true)
        private String name;
        @XmlElement(name = "parameter")
        private List<Parameter> parameters;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<Parameter> getParameters() {
            return parameters;
        }

        public void setParameters(List<Parameter> parameters) {
            this.parameters = parameters;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "")
        public static class Parameter {

            @XmlAttribute(required = true)
            private String name;
            @XmlAttribute(required = true)
            private String value;

            public String getName() {
                return name;
            }

            public void setName(String name) {
                this.name = name;
            }

            public String getValue() {
                return value;
            }

            public void setValue(String value) {
                this.value = value;
            }
        }
    }

}
