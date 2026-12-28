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
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

public class DoctorChecksTest {

    private static final Path HOME_DIR = Path.of("/nonexistent-citrus-doctor-home");
    // Use the production timeout for probe checks; short timeouts flake under parallel CI load.
    private static final Duration PROBE_TIMEOUT = DoctorChecks.DEFAULT_MAVEN_TIMEOUT;

    @Test
    public void shouldAcceptJava21() {
        CheckResult result = checks(env(21, "21.0.2")).checkJavaVersion();
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("21.0.2"));
    }

    @Test
    public void shouldFailJavaBelow21() {
        CheckResult result = checks(env(17, "17.0.9")).checkJavaVersion();
        Assertions.assertEquals(CheckStatus.FAIL, result.status());
        Assertions.assertTrue(result.details().contains("requires Java 21"));
    }

    @Test
    public void shouldReportJBangAndCitrusVersions() {
        Assertions.assertEquals(CheckStatus.OK, checks(env(21, "21.0.2")).checkJBangVersion().status());
        Assertions.assertEquals(CheckStatus.WARN, checks(envWithJBang("unknown")).checkJBangVersion().status());
        Assertions.assertEquals(CheckStatus.OK, checks(env(21, "21.0.2")).checkCitrusVersion().status());
    }

    @Test
    public void shouldResolveCitrusApiFromMavenCentral() {
        AtomicReference<String> requestedGav = new AtomicReference<>();
        AtomicReference<Boolean> snapshotsRequested = new AtomicReference<>();
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) -> {
            requestedGav.set(gav);
            snapshotsRequested.set(snapshots);
            return MavenCentralProbe.Result.ok();
        });

        CheckResult result = checks.checkMavenCentral();

        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertEquals("org.citrusframework:citrus-api:5.3.0-SNAPSHOT", requestedGav.get());
        Assertions.assertTrue(snapshotsRequested.get());
    }

    @Test
    public void shouldResolveCitrusApiWhenProbeIsSlowUnderLoad() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) -> {
            Thread.sleep(150);
            return MavenCentralProbe.Result.ok();
        });

        CheckResult result = checks.checkMavenCentral();

        Assertions.assertEquals(CheckStatus.OK, result.status(), result.details());
        Assertions.assertEquals("org.citrusframework:citrus-api:5.3.0-SNAPSHOT resolved", result.details());
    }

    @Test
    public void shouldWarnWhenResolvedThroughMirrorOrLocalRepository() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) ->
                MavenCentralProbe.Result.resolvedIndirectly());

        CheckResult result = checks.checkMavenCentral();

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("resolved"));
        Assertions.assertTrue(result.details().contains("mirror or local repository"));
    }

    @Test
    public void shouldFailWhenReleaseCannotBeResolved() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2", "4.5.0", Map.of(), HOME_DIR),
                (gav, snapshots) -> MavenCentralProbe.Result.unresolved());

        Assertions.assertEquals(CheckStatus.FAIL, checks.checkMavenCentral().status());
    }

    @Test
    public void shouldWarnWhenSnapshotCannotBeResolved() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) ->
                MavenCentralProbe.Result.unresolved());

        CheckResult result = checks.checkMavenCentral();

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("SNAPSHOT"));
    }

    @Test
    public void shouldFailWhenMavenCentralTimesOut() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) -> {
            Thread.sleep(5_000);
            return MavenCentralProbe.Result.ok();
        }, Duration.ofMillis(50));

        CheckResult result = checks.checkMavenCentral();

        Assertions.assertEquals(CheckStatus.FAIL, result.status());
        Assertions.assertTrue(result.details().contains("Timed out"));
    }

    @Test
    public void shouldWarnOnLowDiskSpaceAndProbeFailure() {
        DoctorChecks low = checks(env(21, "21.0.2"), true, 512L * 1024 * 1024, null);
        Assertions.assertEquals(CheckStatus.WARN, low.checkDiskSpace().status());

        DoctorChecks failing = checks(env(21, "21.0.2"), true, 0, new IOException("no file store"));
        Assertions.assertEquals(CheckStatus.WARN, failing.checkDiskSpace().status());
    }

    @Test
    public void shouldReportMavenVersionAndWarnWhenMissing() {
        CommandRunner present = (command, timeout) -> new CommandExecution(true, 0, false,
                "Apache Maven 3.9.9\nJava version: 21");
        DoctorChecks withMaven = checks(env(21, "21.0.2"), present);
        CheckResult ok = withMaven.checkMaven();
        Assertions.assertEquals(CheckStatus.OK, ok.status());
        Assertions.assertTrue(ok.details().contains("Apache Maven 3.9.9"));

        DoctorChecks missing = checks(env(21, "21.0.2"));
        Assertions.assertEquals(CheckStatus.WARN, missing.checkMaven().status());
    }

    @Test
    public void shouldPreferDockerWhenAvailable() {
        CommandRunner runner = commands(Map.of(
                "docker info", new CommandExecution(true, 0, false, "Server Version: 27.3.1"),
                "podman info", new CommandExecution(true, 0, false, "version: 5.0.0")));
        DoctorChecks checks = checks(env(21, "21.0.2"), runner, true, 2L * 1024 * 1024 * 1024, null);

        ContainerRuntime runtime = checks.detectContainerRuntime();
        CheckResult result = checks.checkDocker(runtime);

        Assertions.assertEquals("Docker", runtime.name());
        Assertions.assertTrue(runtime.available());
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("Docker available"));
        Assertions.assertTrue(result.details().contains("27.3.1"));
    }

    @Test
    public void shouldFallBackToPodman() {
        CommandRunner runner = commands(Map.of(
                "docker info", new CommandExecution(false, -1, false, "docker not found"),
                "podman info", new CommandExecution(true, 0, false, "version: 5.0.0")));
        DoctorChecks checks = checks(env(21, "21.0.2"), runner, true, 2L * 1024 * 1024 * 1024, null);

        ContainerRuntime runtime = checks.detectContainerRuntime();
        CheckResult result = checks.checkDocker(runtime);

        Assertions.assertEquals("Podman", runtime.name());
        Assertions.assertTrue(runtime.available());
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("Podman available"));
    }

    @Test
    public void shouldWarnWhenNoContainerRuntimeAvailable() {
        CommandRunner runner = commands(Map.of(
                "docker info", new CommandExecution(false, -1, false, "docker not found"),
                "podman info", new CommandExecution(false, -1, false, "podman not found")));
        DoctorChecks checks = checks(env(21, "21.0.2"), runner, true, 2L * 1024 * 1024 * 1024, null);

        CheckResult result = checks.checkDocker(checks.detectContainerRuntime());

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("Neither Docker nor Podman"));
    }

    @Test
    public void shouldWarnWhenContainerRuntimeCheckTimesOut() {
        CommandRunner runner = commands(Map.of(
                "docker info", new CommandExecution(true, -1, true, ""),
                "podman info", new CommandExecution(false, -1, false, "podman not found")));
        DoctorChecks checks = checks(env(21, "21.0.2"), runner, true, 2L * 1024 * 1024 * 1024, null);

        CheckResult result = checks.checkDocker(checks.detectContainerRuntime());

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("timed out"));
    }

    @Test
    public void shouldProbeDockerHostAndOnlyReportTestcontainersOverride() {
        Map<String, String> variables = Map.of(
                "DOCKER_HOST", "unix:///var/run/docker.sock",
                "TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE", "unix:///custom/docker.sock",
                "TESTCONTAINERS_RYUK_DISABLED", "true");
        AtomicReference<String> probedHost = new AtomicReference<>();
        DoctorChecks checks = new DoctorChecks(env(21, "21.0.2", variables), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> {
                    probedHost.set(host);
                    return true;
                }, path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals("unix:///var/run/docker.sock", probedHost.get());
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("source: DOCKER_HOST"));
        Assertions.assertTrue(result.details().contains("TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=unix:///custom/docker.sock"));
        Assertions.assertTrue(result.details().contains("DOCKER_HOST=unix:///var/run/docker.sock"));
        Assertions.assertTrue(result.details().contains("TESTCONTAINERS_RYUK_DISABLED=true"));
    }

    @Test
    public void shouldReadDockerHostFromTestcontainersProperties(@TempDir Path homeDir) throws IOException {
        Files.writeString(homeDir.resolve(".testcontainers.properties"),
                "docker.host=unix:///custom/from-properties.sock\n");
        AtomicReference<String> probedHost = new AtomicReference<>();
        DoctorChecks checks = new DoctorChecks(env(21, "21.0.2", Map.of(), homeDir), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> {
                    probedHost.set(host);
                    return true;
                }, path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals("unix:///custom/from-properties.sock", probedHost.get());
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("source: ~/.testcontainers.properties"));
    }

    @Test
    public void shouldUseDockerContextHost() {
        AtomicReference<String> probedHost = new AtomicReference<>();
        CommandRunner runner = commands(Map.of(
                "docker context inspect --format {{.Endpoints.docker.Host}}",
                new CommandExecution(true, 0, false, "unix:///custom/context.sock\n")));
        DoctorChecks checks = new DoctorChecks(env(21, "21.0.2"), runner,
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> {
                    probedHost.set(host);
                    return true;
                }, path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals("unix:///custom/context.sock", probedHost.get());
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("source: docker context"));
    }

    @Test
    @EnabledOnOs({ OS.LINUX, OS.MAC })
    // Unix Docker Desktop/Xdg socket candidates are intentionally omitted on Windows by DoctorChecks.
    public void shouldTryDockerDesktopSocketWhenDefaultUnreachable(@TempDir Path homeDir) {
        String desktopSocket = "unix://" + homeDir.resolve(".docker/run/docker.sock");
        DoctorChecks checks = new DoctorChecks(env(21, "21.0.2", Map.of(), homeDir), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> desktopSocket.equals(host), path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("source: ~/.docker/run/docker.sock"));
    }

    @Test
    @EnabledOnOs({ OS.LINUX, OS.MAC })
    // Unix XDG_RUNTIME_DIR socket resolution is intentionally omitted on Windows by DoctorChecks.
    public void shouldTryXdgRuntimeDirSocketWhenOtherSocketsUnreachable(@TempDir Path runtimeDir) {
        String xdgSocket = "unix://" + runtimeDir.resolve("docker.sock");
        Map<String, String> variables = Map.of("XDG_RUNTIME_DIR", runtimeDir.toString());
        DoctorChecks checks = new DoctorChecks(env(21, "21.0.2", variables, HOME_DIR), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> xdgSocket.equals(host), path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("source: $XDG_RUNTIME_DIR/docker.sock"));
    }

    @Test
    public void shouldWarnWhenDockerSocketUnreachable() {
        DoctorChecks checks = checks(env(21, "21.0.2"), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> false, path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("not reachable"));
    }

    @Test
    public void shouldWarnOnRootlessDocker() {
        DoctorChecks checks = checks(env(21, "21.0.2"), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> true, path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Security Options: rootless", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("Rootless Docker"));
    }

    @Test
    public void shouldWarnOnRootlessPodman() {
        DoctorChecks checks = checks(env(21, "21.0.2"), silentRunner(),
                (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> true, path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
        ContainerRuntime runtime = new ContainerRuntime("Podman", "rootless: true", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("Rootless Podman"));
    }

    @Test
    public void shouldUseMavenCommandForOperatingSystem() {
        Assertions.assertEquals(List.of("mvn.cmd", "--version"), DoctorChecks.mavenCommand("Windows 11"));
        Assertions.assertEquals(List.of("mvn", "--version"), DoctorChecks.mavenCommand("Mac OS X"));
    }

    @Test
    public void shouldRunAllChecksInOrder() {
        List<String> names = checks(env(21, "21.0.2")).runAll().stream().map(CheckResult::check).toList();
        Assertions.assertEquals(List.of("Java", "JBang", "Citrus", "Maven Central",
                "Docker/Podman", "Testcontainers", "Disk space", "Maven"), names);
    }

    private DoctorEnvironment env(int javaFeatureVersion, String javaVersion) {
        return env(javaFeatureVersion, javaVersion, Map.of());
    }

    private DoctorEnvironment env(int javaFeatureVersion, String javaVersion, Map<String, String> variables) {
        return env(javaFeatureVersion, javaVersion, "5.3.0-SNAPSHOT", variables, HOME_DIR);
    }

    private DoctorEnvironment env(int javaFeatureVersion, String javaVersion, Map<String, String> variables,
            Path homeDir) {
        return env(javaFeatureVersion, javaVersion, "5.3.0-SNAPSHOT", variables, homeDir);
    }

    private DoctorEnvironment env(int javaFeatureVersion, String javaVersion, String citrusVersion,
            Map<String, String> variables, Path homeDir) {
        return new DoctorEnvironment(javaFeatureVersion, javaVersion, "Test", "0.130.0",
                citrusVersion, variables, Path.of("/tmp"), homeDir);
    }

    private DoctorEnvironment envWithJBang(String jbangVersion) {
        return new DoctorEnvironment(21, "21.0.2", "Test", jbangVersion,
                "5.3.0-SNAPSHOT", Map.of(), Path.of("/tmp"), HOME_DIR);
    }

    private CommandRunner silentRunner() {
        return (command, timeout) -> new CommandExecution(false, -1, false, "not found");
    }

    private CommandRunner commands(Map<String, CommandExecution> responses) {
        return (command, timeout) -> responses.getOrDefault(String.join(" ", command),
                new CommandExecution(false, -1, false, "not found"));
    }

    private DoctorChecks checks(DoctorEnvironment env) {
        return checks(env, silentRunner(), (gav, snapshots) -> MavenCentralProbe.Result.ok(), host -> true,
                path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
    }

    private DoctorChecks checks(DoctorEnvironment env, CommandRunner runner) {
        return checks(env, runner, (gav, snapshots) -> MavenCentralProbe.Result.ok(), host -> true,
                path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
    }

    private DoctorChecks checksWithMaven(DoctorEnvironment env, MavenCentralProbe maven) {
        return checks(env, silentRunner(), maven, host -> true,
                path -> 2L * 1024 * 1024 * 1024, PROBE_TIMEOUT);
    }

    private DoctorChecks checksWithMaven(DoctorEnvironment env, MavenCentralProbe maven, Duration timeout) {
        return checks(env, silentRunner(), maven, host -> true,
                path -> 2L * 1024 * 1024 * 1024, timeout);
    }

    private DoctorChecks checks(DoctorEnvironment env, boolean socketReachable, long freeSpace, IOException diskFailure) {
        return checks(env, silentRunner(), (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> socketReachable,
                path -> {
                    if (diskFailure != null) {
                        throw diskFailure;
                    }
                    return freeSpace;
                }, PROBE_TIMEOUT);
    }

    private DoctorChecks checks(DoctorEnvironment env, CommandRunner runner, boolean socketReachable,
            long freeSpace, IOException diskFailure) {
        return checks(env, runner, (gav, snapshots) -> MavenCentralProbe.Result.ok(),
                host -> socketReachable,
                path -> {
                    if (diskFailure != null) {
                        throw diskFailure;
                    }
                    return freeSpace;
                }, PROBE_TIMEOUT);
    }

    private DoctorChecks checks(DoctorEnvironment env, CommandRunner runner, MavenCentralProbe maven,
            DockerSocketProbe socket, DiskSpaceProbe disk, Duration timeout) {
        return new DoctorChecks(env, runner, maven, socket, disk, timeout);
    }
}
