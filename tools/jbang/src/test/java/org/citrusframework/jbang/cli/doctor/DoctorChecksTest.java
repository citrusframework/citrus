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
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DoctorChecksTest {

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
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) -> {
            requestedGav.set(gav);
            Assertions.assertTrue(snapshots);
            return true;
        });

        CheckResult result = checks.checkMavenCentral();

        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertEquals("org.citrusframework:citrus-api:5.3.0-SNAPSHOT", requestedGav.get());
    }

    @Test
    public void shouldFailWhenMavenCentralUnreachable() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) -> false);
        Assertions.assertEquals(CheckStatus.FAIL, checks.checkMavenCentral().status());
    }

    @Test
    public void shouldFailWhenMavenCentralTimesOut() {
        DoctorChecks checks = checksWithMaven(env(21, "21.0.2"), (gav, snapshots) -> {
            Thread.sleep(5_000);
            return true;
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
    public void shouldUseTestcontainersSocketOverrideAndReportEnv() {
        Map<String, String> variables = Map.of(
                "DOCKER_HOST", "unix:///var/run/docker.sock",
                "TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE", "unix:///custom/docker.sock",
                "TESTCONTAINERS_RYUK_DISABLED", "true");
        AtomicReference<String> probedHost = new AtomicReference<>();
        DoctorChecks checks = new DoctorChecks(env(21, "21.0.2", variables), silentRunner(), (gav, snapshots) -> true,
                host -> {
                    probedHost.set(host);
                    return true;
                }, path -> 2L * 1024 * 1024 * 1024, Duration.ofMillis(100));
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals("unix:///custom/docker.sock", probedHost.get());
        Assertions.assertEquals(CheckStatus.OK, result.status());
        Assertions.assertTrue(result.details().contains("TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=unix:///custom/docker.sock"));
        Assertions.assertTrue(result.details().contains("DOCKER_HOST=unix:///var/run/docker.sock"));
        Assertions.assertTrue(result.details().contains("TESTCONTAINERS_RYUK_DISABLED=true"));
    }

    @Test
    public void shouldWarnWhenDockerSocketUnreachable() {
        DoctorChecks checks = checks(env(21, "21.0.2"), silentRunner(), (gav, snapshots) -> true,
                host -> false, path -> 2L * 1024 * 1024 * 1024, Duration.ofMillis(100));
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Server Version: 27.3.1", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("not reachable"));
    }

    @Test
    public void shouldWarnOnRootlessDocker() {
        DoctorChecks checks = checks(env(21, "21.0.2"), silentRunner(), (gav, snapshots) -> true,
                host -> true, path -> 2L * 1024 * 1024 * 1024, Duration.ofMillis(100));
        ContainerRuntime runtime = new ContainerRuntime("Docker", "Security Options: rootless", true, false);

        CheckResult result = checks.checkTestcontainers(runtime);

        Assertions.assertEquals(CheckStatus.WARN, result.status());
        Assertions.assertTrue(result.details().contains("Rootless Docker"));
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
        return new DoctorEnvironment(javaFeatureVersion, javaVersion, "Test", "0.130.0",
                "5.3.0-SNAPSHOT", variables, Path.of("/tmp"));
    }

    private DoctorEnvironment envWithJBang(String jbangVersion) {
        return new DoctorEnvironment(21, "21.0.2", "Test", jbangVersion,
                "5.3.0-SNAPSHOT", Map.of(), Path.of("/tmp"));
    }

    private CommandRunner silentRunner() {
        return (command, timeout) -> new CommandExecution(false, -1, false, "not found");
    }

    private CommandRunner commands(Map<String, CommandExecution> responses) {
        return (command, timeout) -> responses.getOrDefault(String.join(" ", command),
                new CommandExecution(false, -1, false, "not found"));
    }

    private DoctorChecks checks(DoctorEnvironment env) {
        return checks(env, silentRunner(), (gav, snapshots) -> true, host -> true,
                path -> 2L * 1024 * 1024 * 1024, Duration.ofMillis(100));
    }

    private DoctorChecks checks(DoctorEnvironment env, CommandRunner runner) {
        return checks(env, runner, (gav, snapshots) -> true, host -> true,
                path -> 2L * 1024 * 1024 * 1024, Duration.ofMillis(100));
    }

    private DoctorChecks checksWithMaven(DoctorEnvironment env, MavenCentralProbe maven) {
        return checks(env, silentRunner(), maven, host -> true,
                path -> 2L * 1024 * 1024 * 1024, Duration.ofMillis(100));
    }

    private DoctorChecks checksWithMaven(DoctorEnvironment env, MavenCentralProbe maven, Duration timeout) {
        return checks(env, silentRunner(), maven, host -> true,
                path -> 2L * 1024 * 1024 * 1024, timeout);
    }

    private DoctorChecks checks(DoctorEnvironment env, boolean socketReachable, long freeSpace, IOException diskFailure) {
        return checks(env, silentRunner(), (gav, snapshots) -> true, host -> socketReachable,
                path -> {
                    if (diskFailure != null) {
                        throw diskFailure;
                    }
                    return freeSpace;
                }, Duration.ofMillis(100));
    }

    private DoctorChecks checks(DoctorEnvironment env, CommandRunner runner, boolean socketReachable,
            long freeSpace, IOException diskFailure) {
        return checks(env, runner, (gav, snapshots) -> true, host -> socketReachable,
                path -> {
                    if (diskFailure != null) {
                        throw diskFailure;
                    }
                    return freeSpace;
                }, Duration.ofMillis(100));
    }

    private DoctorChecks checks(DoctorEnvironment env, CommandRunner runner, MavenCentralProbe maven,
            DockerSocketProbe socket, DiskSpaceProbe disk, Duration timeout) {
        return new DoctorChecks(env, runner, maven, socket, disk, timeout);
    }
}
