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
package org.citrusframework.grpc.integration;

import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.grpc.client.GrpcClient;
import org.citrusframework.grpc.endpoint.builder.GrpcEndpoints;
import org.citrusframework.grpc.server.GrpcServer;
import org.citrusframework.spi.BindToRegistry;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.test.context.ContextConfiguration;

import static org.citrusframework.util.SocketUtils.findAvailableTcpPort;

/**
 * Runs gRPC client and simulator from a YAML test.
 */
@Isolated("gRPC loader ITs share the cached Citrus Spring context and bind fixed base ports under parallel classes")
@CitrusSpringSupport
@ContextConfiguration(classes = CitrusSpringConfig.class)
public class GrpcYamlIT {

    private static final int PORT = findAvailableTcpPort(18880, 29000);

    @BindToRegistry
    private final GrpcServer simulator = GrpcEndpoints.grpc().server()
            .port(PORT)
            .descriptors("classpath:descriptors/test-protos.binpb", "classpath:org/citrusframework/grpc/streaming/petstore.proto")
            .timeout(5000L)
            .autoStart(true)
            .initialize()
            .build();

    @BindToRegistry
    private final GrpcClient client = GrpcEndpoints.grpc().client()
            .target("localhost:" + PORT)
            .descriptors("classpath:descriptors/test-protos.binpb", "classpath:org/citrusframework/grpc/streaming/petstore.proto")
            .timeout(5000L)
            .build();

    @Test
    @CitrusTestSource(type = TestLoader.YAML, name = "grpc-yaml.citrus.it",
            packageName = "org.citrusframework.grpc.integration")
    public void grpcYaml() {
    }
}
