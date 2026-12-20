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

package org.citrusframework.jbang.cli.version;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Fetches the list of published Citrus versions from Maven Central.
 */
public class MavenCentralVersionClient {

    public static final String DEFAULT_URL = "https://search.maven.org/solrsearch/select?q=g:org.citrusframework+AND+a:citrus-bom&core=gav&rows=200&wt=json";

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(15);

    private final URI uri;
    private final Duration timeout;

    public MavenCentralVersionClient() {
        this(DEFAULT_URL, DEFAULT_TIMEOUT);
    }

    public MavenCentralVersionClient(String url, Duration timeout) {
        this.uri = URI.create(url);
        this.timeout = timeout == null ? DEFAULT_TIMEOUT : timeout;
    }

    public String fetch() throws IOException {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(timeout)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("Maven Central returned HTTP " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while querying Maven Central", e);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid Maven Central URL: " + uri, e);
        }
    }
}
