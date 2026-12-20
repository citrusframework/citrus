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
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.citrusframework.jbang.cli.maven.MavenDependencyResolver;

public class DoctorChecks {

    static final Duration COMMAND_TIMEOUT = Duration.ofSeconds(10);
    static final Duration DEFAULT_MAVEN_TIMEOUT = Duration.ofSeconds(30);
    static final long MIN_FREE_SPACE = 1024L * 1024 * 1024;

    private final DoctorEnvironment environment;
    private final CommandRunner commandRunner;
    private final MavenCentralProbe mavenCentralProbe;
    private final DockerSocketProbe dockerSocketProbe;
    private final DiskSpaceProbe diskSpaceProbe;
    private final Duration mavenTimeout;

    DoctorChecks(DoctorEnvironment environment, CommandRunner commandRunner, MavenCentralProbe mavenCentralProbe,
            DockerSocketProbe dockerSocketProbe, DiskSpaceProbe diskSpaceProbe, Duration mavenTimeout) {
        this.environment = environment;
        this.commandRunner = commandRunner;
        this.mavenCentralProbe = mavenCentralProbe;
        this.dockerSocketProbe = dockerSocketProbe;
        this.diskSpaceProbe = diskSpaceProbe;
        this.mavenTimeout = mavenTimeout;
    }

    public static DoctorChecks defaults() {
        MavenDependencyResolver resolver = new MavenDependencyResolver();
        return new DoctorChecks(
                DoctorEnvironment.system(),
                new ProcessCommandRunner(),
                (gav, snapshots) -> !resolver.resolve(gav, snapshots, false).isEmpty(),
                new DefaultDockerSocketProbe(),
                path -> Files.getFileStore(path).getUsableSpace(),
                DEFAULT_MAVEN_TIMEOUT);
    }

    public List<CheckResult> runAll() {
        return List.of(
                checkJavaVersion(),
                checkJBangVersion(),
                checkCitrusVersion(),
                checkMavenCentral(),
                checkDiskSpace(),
                checkMaven());
    }

    CheckResult checkJavaVersion() {
        String details = environment.javaVersion() + " (" + environment.javaVendor() + ")";
        if (environment.javaFeatureVersion() >= 21) {
            return new CheckResult("Java", CheckStatus.OK, details);
        }
        return new CheckResult("Java", CheckStatus.FAIL,
                environment.javaVersion() + " (requires Java 21 or newer)");
    }

    CheckResult checkJBangVersion() {
        String version = environment.jbangVersion();
        if (version == null || version.isBlank() || "unknown".equalsIgnoreCase(version)) {
            return new CheckResult("JBang", CheckStatus.WARN, "Not detected");
        }
        return new CheckResult("JBang", CheckStatus.OK, version);
    }

    CheckResult checkCitrusVersion() {
        String version = environment.citrusVersion();
        if (version == null || version.isBlank()) {
            return new CheckResult("Citrus", CheckStatus.WARN, "Unknown Citrus version");
        }
        return new CheckResult("Citrus", CheckStatus.OK, version);
    }

    CheckResult checkMavenCentral() {
        String version = environment.citrusVersion();
        if (version == null || version.isBlank()) {
            return new CheckResult("Maven Central", CheckStatus.WARN,
                    "Cannot check Maven Central without a Citrus version");
        }

        String gav = "org.citrusframework:citrus-api:" + version;
        boolean useSnapshots = version.contains("-SNAPSHOT");
        ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "citrus-doctor-maven-central");
            thread.setDaemon(true);
            return thread;
        });
        Future<Boolean> future = executor.submit(() -> mavenCentralProbe.isReachable(gav, useSnapshots));
        try {
            boolean reachable = future.get(mavenTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (reachable) {
                return new CheckResult("Maven Central", CheckStatus.OK, gav + " resolved");
            }
            return new CheckResult("Maven Central", CheckStatus.FAIL, "Unable to resolve " + gav);
        } catch (TimeoutException e) {
            future.cancel(true);
            return new CheckResult("Maven Central", CheckStatus.FAIL, "Timed out resolving " + gav);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            return new CheckResult("Maven Central", CheckStatus.FAIL,
                    "Unable to resolve " + gav + ": " + message(cause));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return new CheckResult("Maven Central", CheckStatus.FAIL,
                    "Unable to resolve " + gav + ": interrupted");
        } finally {
            executor.shutdownNow();
        }
    }

    CheckResult checkDiskSpace() {
        try {
            long usableSpace = diskSpaceProbe.usableSpace(environment.tempDir());
            String details = formatBytes(usableSpace) + " free in " + environment.tempDir();
            if (usableSpace < MIN_FREE_SPACE) {
                return new CheckResult("Disk space", CheckStatus.WARN, details);
            }
            return new CheckResult("Disk space", CheckStatus.OK, details);
        } catch (IOException e) {
            return new CheckResult("Disk space", CheckStatus.WARN,
                    "Unable to check disk space in " + environment.tempDir() + ": " + message(e));
        }
    }

    CheckResult checkMaven() {
        CommandExecution execution = commandRunner.run(List.of("mvn", "--version"), COMMAND_TIMEOUT);
        if (execution.succeeded()) {
            String firstLine = execution.output().lines().findFirst().orElse("Maven available");
            return new CheckResult("Maven", CheckStatus.OK, firstLine);
        }
        if (execution.timedOut()) {
            return new CheckResult("Maven", CheckStatus.WARN,
                    "Timed out checking Maven (only needed for 'citrus export')");
        }
        return new CheckResult("Maven", CheckStatus.WARN,
                "Not found on PATH (only needed for 'citrus export')");
    }

    private static String formatBytes(long bytes) {
        double gigabytes = bytes / (1024.0 * 1024.0 * 1024.0);
        return String.format(Locale.ROOT, "%.1f GB", gigabytes);
    }

    private static String message(Throwable throwable) {
        return throwable.getMessage() == null ? throwable.getClass().getSimpleName() : throwable.getMessage();
    }
}
