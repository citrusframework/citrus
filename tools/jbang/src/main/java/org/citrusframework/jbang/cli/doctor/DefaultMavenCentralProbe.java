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

import java.util.List;
import java.util.function.Supplier;

import org.apache.camel.tooling.maven.MavenArtifact;
import org.citrusframework.jbang.cli.maven.MavenDependencyResolver;

/**
 * Resolves the Citrus artifact through the configured Maven repositories, mirrors, and proxies.
 * A direct Maven Central probe is used as a supplementary connectivity signal only.
 */
public class DefaultMavenCentralProbe implements MavenCentralProbe {

    @FunctionalInterface
    interface ArtifactResolver {
        List<MavenArtifact> resolve(String gav, boolean useSnapshots, boolean transitive);
    }

    private final Supplier<ArtifactResolver> resolverSupplier;
    private final HttpMavenCentralProbe directProbe;
    private volatile ArtifactResolver resolver;

    public DefaultMavenCentralProbe() {
        this(() -> {
            MavenDependencyResolver delegate = new MavenDependencyResolver();
            return (gav, snapshots, transitive) -> delegate.resolve(gav, snapshots, transitive);
        }, new HttpMavenCentralProbe());
    }

    DefaultMavenCentralProbe(MavenDependencyResolver resolver, HttpMavenCentralProbe directProbe) {
        this(() -> (gav, snapshots, transitive) -> resolver.resolve(gav, snapshots, transitive), directProbe);
    }

    DefaultMavenCentralProbe(ArtifactResolver resolver, HttpMavenCentralProbe directProbe) {
        this(() -> resolver, directProbe);
    }

    private DefaultMavenCentralProbe(Supplier<ArtifactResolver> resolverSupplier, HttpMavenCentralProbe directProbe) {
        this.resolverSupplier = resolverSupplier;
        this.directProbe = directProbe;
    }

    @Override
    public Result probe(String gav, boolean useSnapshots) throws Exception {
        boolean resolved = !resolver().resolve(gav, useSnapshots, false).isEmpty();
        if (!resolved && !useSnapshots) {
            return Result.unresolved();
        }

        boolean directReachable;
        try {
            directReachable = directProbe.isReachable(gav, useSnapshots);
        } catch (Exception e) {
            if (!resolved) {
                throw e;
            }
            directReachable = false;
        }
        return new Result(resolved, directReachable);
    }

    private ArtifactResolver resolver() {
        ArtifactResolver current = resolver;
        if (current == null) {
            synchronized (this) {
                current = resolver;
                if (current == null) {
                    current = resolverSupplier.get();
                    resolver = current;
                }
            }
        }
        return current;
    }
}
