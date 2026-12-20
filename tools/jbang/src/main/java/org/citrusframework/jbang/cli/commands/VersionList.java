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
package org.citrusframework.jbang.cli.commands;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.github.freva.asciitable.AsciiTable;
import com.github.freva.asciitable.Column;
import com.github.freva.asciitable.HorizontalAlign;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Option;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.version.MavenCentralVersionClient;
import org.citrusframework.jbang.cli.version.VersionCache;
import org.citrusframework.jbang.cli.version.VersionCatalog;
import org.citrusframework.jbang.cli.version.VersionInfo;
import org.citrusframework.jbang.cli.version.VersionMetadata;

import static org.citrusframework.jbang.cli.CitrusJBangMain.Settings.getVersionCacheFile;
import static org.citrusframework.jbang.cli.CitrusJBangMain.Settings.getVersionCacheTtl;
import static org.citrusframework.jbang.cli.CitrusJBangMain.Settings.getVersionListUrl;

@CommandDefinition(name = "list", description = "List available Citrus versions", generateHelp = true)
public class VersionList extends CitrusCommand {

    @Option(name = "from-version", description = "Show versions starting from this version")
    String fromVersion;

    @Option(name = "to-version", description = "Show versions up to this version")
    String toVersion;

    @Option(name = "lts", description = "Only show LTS releases", hasValue = false)
    boolean lts;

    @Option(name = "fresh", description = "Re-fetch from Maven Central (bypass cache)", hasValue = false)
    boolean fresh;

    @Option(name = "json", description = "Output as JSON", hasValue = false)
    boolean json;

    @Option(name = "sort", description = "Sort by version or date", defaultValue = "version")
    String sort;

    @Option(name = "ttl", aliases = {"cache-ttl"}, description = "Cache time-to-live (e.g. 24h, 30m or PT24H)")
    String ttl;

    @ParentCommand
    CitrusJBangMain parent;

    public VersionList() {
        super(null);
    }

    public VersionList(CitrusJBangMain main) {
        super(main);
    }

    @Override
    public CitrusJBangMain getMain() {
        if (super.getMain() == null) {
            setMain(parent);
        }
        return super.getMain();
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) throws org.aesh.command.CommandException, InterruptedException {
        return result(call());
    }

    int call() {
        try {
            Duration cacheTtl = VersionCache.parseTtl(ttl != null ? ttl : getVersionCacheTtl());
            VersionCache cache = new VersionCache(Path.of(getVersionCacheFile()), cacheTtl);

            VersionMetadata metadata = VersionMetadata.loadDefault();

            List<VersionInfo> parsed = null;
            if (!fresh) {
                Optional<String> cached = cache.readIfFresh();
                if (cached.isPresent()) {
                    try {
                        parsed = VersionCatalog.parseMavenMetadata(cached.get(), metadata);
                    } catch (IllegalArgumentException e) {
                        // Treat malformed cache as a miss and re-fetch.
                    }
                }
            }

            if (parsed == null) {
                parsed = fetchFromMavenCentral(cache, metadata);
            }

            List<VersionInfo> versions = VersionCatalog.filterAndSort(
                    parsed, fromVersion, toVersion, lts, sort);

            if (json) {
                printer().println(JsonSupport.json().writeValueAsString(versions));
            } else {
                printTable(versions);
            }
            return 0;
        } catch (Exception e) {
            printer().printErr("Failed to list Citrus versions: " + message(e));
            return 1;
        }
    }

    private List<VersionInfo> fetchFromMavenCentral(VersionCache cache, VersionMetadata metadata) throws Exception {
        String payload;
        try {
            payload = createClient().fetch();
        } catch (Exception fetchError) {
            if (!fresh) {
                try {
                    Optional<String> stale = cache.read();
                    if (stale.isPresent()) {
                        try {
                            List<VersionInfo> versions = VersionCatalog.parseMavenMetadata(stale.get(), metadata);
                            printer().printWarn("Maven Central is unreachable (" + message(fetchError)
                                    + "), using cached version list");
                            return versions;
                        } catch (IllegalArgumentException ignored) {
                            // Ignore malformed stale cache.
                        }
                    }
                } catch (IOException cacheError) {
                    fetchError.addSuppressed(cacheError);
                }
            }
            throw new IllegalStateException("Maven Central is unreachable: " + message(fetchError), fetchError);
        }

        List<VersionInfo> versions = VersionCatalog.parseMavenMetadata(payload, metadata);
        try {
            cache.write(payload);
        } catch (IOException cacheError) {
            printer().printWarn("unable to cache Citrus version list: " + message(cacheError));
        }
        return versions;
    }

    private void printTable(List<VersionInfo> versions) {
        printer().println(AsciiTable.getTable(AsciiTable.NO_BORDERS, versions, Arrays.asList(
                new Column().header("VERSION").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.LEFT)
                        .with(VersionInfo::version),
                new Column().header("RELEASE DATE").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.LEFT)
                        .with(v -> v.releaseDate() == null ? "" : v.releaseDate()),
                new Column().header("JDK").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.LEFT)
                        .with(VersionInfo::jdk),
                new Column().header("LTS").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.CENTER)
                        .with(v -> v.lts() ? "✓" : ""))));
    }

    protected MavenCentralVersionClient createClient() {
        return new MavenCentralVersionClient(getVersionListUrl(), Duration.ofSeconds(15));
    }

    private static String message(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }
}
