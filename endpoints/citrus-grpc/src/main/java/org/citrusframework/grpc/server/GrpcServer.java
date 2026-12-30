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

package org.citrusframework.grpc.server;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import io.grpc.Grpc;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.citrusframework.base.server.AbstractServer;
import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.endpoint.direct.DirectEndpointAdapter;
import org.citrusframework.endpoint.direct.DirectSyncEndpointConfiguration;
import org.citrusframework.grpc.descriptor.GrpcDescriptorRegistry;
import org.citrusframework.grpc.message.GrpcMessageCodec;
import org.citrusframework.grpc.tls.GrpcTlsSupport;
import org.citrusframework.message.DefaultMessageCorrelator;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.MessageCorrelator;
import org.citrusframework.message.MessageQueue;
import org.citrusframework.messaging.Consumer;
import org.citrusframework.messaging.Producer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * gRPC simulator endpoint. It serves the configured services on a real grpc-java server and turns
 * every incoming call into a Citrus message on its inbound queue; the test receives the call and
 * sends responses, stream messages or a final status.
 */
public class GrpcServer extends AbstractServer implements AddressableEndpoint {

    private static final Logger LOG = LoggerFactory.getLogger(GrpcServer.class);

    private final GrpcServerEndpointConfiguration configuration;
    private final MessageCorrelator correlator = new DefaultMessageCorrelator();

    private GrpcDescriptorRegistry descriptorRegistry;
    private GrpcMessageCodec codec;
    private ServerCallRegistry calls;
    private ScheduledExecutorService scheduler;
    private ExecutorService adapterExecutor;
    private Server server;
    private MessageQueue inboundQueue;
    private boolean testDriven;
    private boolean dynamicPort;
    private String correlationKeyName;

    public GrpcServer() {
        this(new GrpcServerEndpointConfiguration());
    }

    public GrpcServer(GrpcServerEndpointConfiguration configuration) {
        this.configuration = configuration;
        setAutoStart(true);
    }

    @Override
    public GrpcServerEndpointConfiguration getEndpointConfiguration() {
        return configuration;
    }

    @Override
    public String getEndpointAddress() {
        return configuration.getPort() > 0 ? "localhost:" + configuration.getPort() : null;
    }

    @Override
    public void initialize() {
        if (calls != null && scheduler != null) {
            // already initialized - the server and its call registry are running
            return;
        }

        boolean autoStart = isAutoStart();
        setAutoStart(false);

        super.initialize();

        this.testDriven = getEndpointAdapter() instanceof DirectEndpointAdapter;
        if (testDriven) {
            DirectSyncEndpointConfiguration adapterConfiguration =
                    (DirectSyncEndpointConfiguration) getEndpointAdapter().getEndpoint().getEndpointConfiguration();
            this.inboundQueue = adapterConfiguration.getQueue();
            if (inboundQueue instanceof DefaultMessageQueue defaultQueue) {
                defaultQueue.setPollingInterval(configuration.getPollingInterval());
            }
        }

        this.descriptorRegistry = new GrpcDescriptorRegistry(configuration.getDescriptors(), configuration.getProtoPaths());
        this.codec = new GrpcMessageCodec(descriptorRegistry, configuration.isOmitDefaultValues());
        if (calls == null) {
            this.calls = new ServerCallRegistry();
        }
        this.correlationKeyName = correlator.getCorrelationKeyName(getName());
        this.scheduler = createScheduler();
        this.adapterExecutor = createAdapterExecutor();

        setAutoStart(autoStart);
        if (autoStart && !isRunning()) {
            start();
        }
    }

    @Override
    protected void startup() {
        if (server != null) {
            return;
        }

        if (scheduler == null) {
            // the server was stopped before - recreate the timeout scheduler so that a restart works
            scheduler = createScheduler();
        }

        if (adapterExecutor == null) {
            // the server was stopped before - recreate the adapter executor so that a restart works
            adapterExecutor = createAdapterExecutor();
        }

        if (dynamicPort) {
            // the initial start requested an OS-assigned port - request a fresh one on restart
            configuration.setPort(0);
        }

        ServerBuilder<?> builder = configuration.isTls()
                ? Grpc.newServerBuilderForPort(configuration.getPort(),
                        GrpcTlsSupport.serverCredentials(configuration.getCertificateChain(), configuration.getPrivateKey()))
                : ServerBuilder.forPort(configuration.getPort());

        builder.fallbackHandlerRegistry(new DynamicCallHandler(configuration, descriptorRegistry, codec,
                calls, inboundQueue, getEndpointAdapter(), testDriven, scheduler, adapterExecutor));

        try {
            this.server = builder.build().start();
        } catch (java.io.IOException e) {
            throw new org.citrusframework.exceptions.CitrusRuntimeException(
                    String.format("Failed to start gRPC server on port %d", configuration.getPort()), e);
        }

        if (configuration.getPort() == 0) {
            // the OS has assigned the actual port - expose it for late binding in tests
            dynamicPort = true;
            configuration.setPort(this.server.getPort());
        }

        LOG.info("Started gRPC server on port {}", configuration.getPort());
    }

    @Override
    protected void shutdown() {
        if (server != null) {
            server.shutdown();
            try {
                if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                    server.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                server.shutdownNow();
            }
            server = null;
        }

        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }

        if (adapterExecutor != null) {
            adapterExecutor.shutdownNow();
            adapterExecutor = null;
        }

        if (calls != null) {
            calls.clear();
        }

        LOG.info("Stopped gRPC server on port {}", configuration.getPort());
    }

    private ScheduledExecutorService createScheduler() {
        return Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, getName() + "-grpc-timeout");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Creates the executor that handles calls answered by a custom endpoint adapter. The adapter may
     * block while waiting for the system under test, so it must not run on the timeout scheduler.
     *
     * @return the executor service for endpoint adapter calls
     */
    private ExecutorService createAdapterExecutor() {
        return Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, getName() + "-grpc-adapter");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public Consumer createConsumer() {
        if (testDriven && inboundQueue != null) {
            return new GrpcServerConsumer(inboundQueue, correlationKeyName, configuration.getTimeout());
        }
        return super.createConsumer();
    }

    @Override
    public Producer createProducer() {
        if (testDriven && inboundQueue != null) {
            return new GrpcServerProducer(calls, codec, correlationKeyName, getName() + ":producer");
        }
        return super.createProducer();
    }
}
