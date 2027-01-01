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

package org.citrusframework.endpoint;

import org.citrusframework.util.StringUtils;

/**
 * Builds the address of an {@link AddressableEndpoint} from its parts.
 */
public final class EndpointAddresses {

    private EndpointAddresses() {
        // utility class
    }

    /**
     * Gets the URL of a server that listens on this machine.
     * @return the URL, or null when the port is not known, for example because the server has not started yet
     */
    public static String localUrl(String scheme, int port) {
        return url(scheme, "localhost", port);
    }

    /**
     * Gets the URL of a host and port.
     * @return the URL, or null when the host or the port is not known
     */
    public static String url(String scheme, String host, int port) {
        if (!StringUtils.hasText(host) || port <= 0) {
            return null;
        }

        boolean ipv6 = host.contains(":") && !host.startsWith("[");
        return scheme + "://" + (ipv6 ? "[" + host + "]" : host) + ":" + port;
    }

    /**
     * Appends a path to a URL, with one slash in between.
     * @param url the URL, can be null
     * @param path the path, can be null, empty or a slash when there is nothing to append
     * @return the URL with the path, or null when there is no URL
     */
    public static String appendPath(String url, String path) {
        String relativePath = path == null ? "" : path.trim().replaceAll("^/+", "");
        if (url == null || relativePath.isEmpty()) {
            return url;
        }

        return url.replaceAll("/+$", "") + "/" + relativePath;
    }
}
