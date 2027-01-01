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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Checks Maven Central connectivity by requesting the Citrus API POM for the current version.
 */
public class HttpMavenCentralProbe {

    static final String DEFAULT_BASE_URL = "https://repo1.maven.org/maven2";
    static final String DEFAULT_SNAPSHOT_BASE_URL = "https://central.sonatype.com/repository/maven-snapshots";
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    private final String baseUrl;
    private final String snapshotBaseUrl;
    private final Duration timeout;

    public HttpMavenCentralProbe() {
        this(DEFAULT_BASE_URL, DEFAULT_SNAPSHOT_BASE_URL, DEFAULT_TIMEOUT);
    }

    HttpMavenCentralProbe(String baseUrl, Duration timeout) {
        this(baseUrl, baseUrl, timeout);
    }

    HttpMavenCentralProbe(String baseUrl, String snapshotBaseUrl, Duration timeout) {
        this.baseUrl = stripTrailingSlash(baseUrl);
        this.snapshotBaseUrl = stripTrailingSlash(snapshotBaseUrl);
        this.timeout = timeout == null ? DEFAULT_TIMEOUT : timeout;
    }

    public boolean isReachable(String gav, boolean useSnapshots) throws Exception {
        String[] parts = gav.split(":");
        if (parts.length != 3) {
            throw new IOException("Invalid Maven coordinates: " + gav);
        }
        String groupPath = parts[0].replace('.', '/');
        String repositoryBaseUrl = useSnapshots ? snapshotBaseUrl : baseUrl;
        String url = repositoryBaseUrl + "/" + groupPath + "/" + parts[1] + "/" + parts[2]
                + "/" + parts[1] + "-" + parts[2] + ".pom";

        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(timeout)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(timeout)
                    .GET()
                    .build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while contacting Maven Central", e);
        }
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
