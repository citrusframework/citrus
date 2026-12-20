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

package org.citrusframework.jbang.cli.doctor;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;

public class DefaultDockerSocketProbe implements DockerSocketProbe {

    private static final int TCP_CONNECT_TIMEOUT_MILLIS = 1000;

    @Override
    public boolean isReachable(String dockerHost) {
        if (dockerHost == null || dockerHost.isBlank()) {
            return false;
        }

        try {
            String host = dockerHost.trim();
            if (host.startsWith("unix://")) {
                return probeUnixSocket(host.substring("unix://".length()));
            }
            if (host.startsWith("tcp://")) {
                return probeTcpSocket(host.substring("tcp://".length()));
            }
            if (host.startsWith("npipe://")) {
                return Files.exists(Path.of(host.substring("npipe://".length())));
            }
            if (host.startsWith("/")) {
                return probeUnixSocket(host);
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean probeUnixSocket(String socketPath) throws Exception {
        if (socketPath.isBlank()) {
            return false;
        }
        try (SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            channel.connect(UnixDomainSocketAddress.of(Path.of(socketPath)));
            return true;
        }
    }

    private static boolean probeTcpSocket(String authority) throws Exception {
        int colon = authority.lastIndexOf(':');
        if (colon <= 0 || colon == authority.length() - 1) {
            return false;
        }
        String host = authority.substring(0, colon);
        int port = Integer.parseInt(authority.substring(colon + 1));
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), TCP_CONNECT_TIMEOUT_MILLIS);
            return true;
        }
    }
}
