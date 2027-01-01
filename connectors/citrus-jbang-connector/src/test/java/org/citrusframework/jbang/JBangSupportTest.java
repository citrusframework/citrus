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

package org.citrusframework.jbang;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class JBangSupportTest {

    private static final List<String> CMD = List.of("cmd.exe", "/c");
    private static final List<String> SH = List.of("sh", "-c");
    private static final List<String> BASH = List.of("/bin/bash", "-c");

    private static final List<String> CMD_LINE_ARGS = List.of(
            "",
            "version",
            "run \"hello world\"",
            "\"hello world\" run",
            "-Dname=\"value\" run",
            "-Dname=\"my value\" --cp=foo.jar --cp=bar.jar run \"hello world\"");

    @TempDir
    private Path tempDir;

    @Test
    public void shouldUseCmdOnWindows() {
        for (String executable : List.of("jbang", "jbang.cmd", "jbang.exe",
                "C:\\tools\\jbang.exe", "C:\\tools\\JBANG.EXE", "C:\\tools\\jbang.cmd")) {
            Assertions.assertEquals(CMD, JBangSupport.getShellCommand(executable, true, false), executable);
        }
    }

    @Test
    public void shouldUseShellForScriptPathOnWindows() {
        // JBANG_LAUNCH_CMD points to the Bash script when JBang has been started from Git Bash
        Assertions.assertEquals(SH, JBangSupport.getShellCommand("/c/tools/jbang", true, false));
    }

    @Test
    public void shouldUseBashOnCygwin() {
        Assertions.assertEquals(BASH, JBangSupport.getShellCommand("jbang", true, true));
        Assertions.assertEquals(BASH, JBangSupport.getShellCommand("/cygdrive/c/tools/jbang", true, false));
        Assertions.assertEquals(CMD, JBangSupport.getShellCommand("jbang.cmd", true, true));
    }

    @Test
    public void shouldUseShellOnUnix() {
        Assertions.assertEquals(SH, JBangSupport.getShellCommand("jbang", false, false));
        Assertions.assertEquals(SH, JBangSupport.getShellCommand("/usr/bin/jbang", false, false));
    }

    @Test
    public void shouldNotQuoteExecutableWithoutSpace() {
        String args = "-Dname=\"value\" run \"hello world\"";
        Assertions.assertEquals(List.of("cmd.exe", "/c", "C:\\tools\\jbang.cmd " + args),
                JBangSupport.getCommand("C:\\tools\\jbang.cmd", args, true, false));
        Assertions.assertEquals(List.of("sh", "-c", "/opt/tools/jbang " + args),
                JBangSupport.getCommand("/opt/tools/jbang", args, false, false));
        Assertions.assertEquals(List.of("sh", "-c", "$HOME/bin/jbang " + args),
                JBangSupport.getCommand("$HOME/bin/jbang", args, false, false));
    }

    @Test
    public void shouldQuoteExecutableWithSpaceForCmd() {
        // cmd.exe removes the outer quotes
        List<String> expected = List.of("cmd.exe", "/c", "\"\"C:\\my tools\\jbang.cmd\" run \"hello world\"\"");

        for (String executable : List.of("C:\\my tools\\jbang.cmd", "\"C:\\my tools\\jbang.cmd\"", "'C:\\my tools\\jbang.cmd'")) {
            Assertions.assertEquals(expected,
                    JBangSupport.getCommand(executable, "run \"hello world\"", true, false), executable);
        }
    }

    @Test
    public void shouldQuoteExecutableWithSpaceForShell() {
        Assertions.assertEquals(List.of("sh", "-c", "'/opt/my tools/jbang' version"),
                JBangSupport.getCommand("/opt/my tools/jbang", "version", false, false));
        Assertions.assertEquals(List.of("sh", "-c", "'/c/my tools/jbang' version"),
                JBangSupport.getCommand("/c/my tools/jbang", "version", true, false));
        Assertions.assertEquals(List.of("sh", "-c", "'/c/my tools/jbang' version"),
                JBangSupport.getCommand("\"/c/my tools/jbang\"", "version", true, false));
        Assertions.assertEquals(List.of("/bin/bash", "-c", "'/cygdrive/c/my tools/jbang' version"),
                JBangSupport.getCommand("/cygdrive/c/my tools/jbang", "version", true, false));
        Assertions.assertEquals(List.of("sh", "-c", "'/home/John O'\\''Brien/jbang' version"),
                JBangSupport.getCommand("/home/John O'Brien/jbang", "version", false, false));
    }

    @Test
    public void shouldNotQuoteExecutableTwiceForShell() {
        for (String executable : List.of("\"$HOME/my tools/jbang\"", "'/opt/my tools/jbang'", "/opt/my\\ tools/jbang")) {
            Assertions.assertEquals(List.of("sh", "-c", executable + " version"),
                    JBangSupport.getCommand(executable, "version", false, false));
        }
    }

    @Test
    public void shouldEscapeShellCommandOnWindows() {
        String args = "-Dname=\"my value\" run \"hello world\" 'a b' \"C:\\\\my dir\\\\\" $HOME C:\\";
        String escaped = "-Dname=\\\"my value\\\" run \\\"hello world\\\" 'a b' \\\"C:\\\\\\\\my dir\\\\\\\\\\\" $HOME C:\\";

        Assertions.assertEquals(List.of("sh", "-c", "/c/tools/jbang " + escaped),
                JBangSupport.getCommand("/c/tools/jbang", args, true, false));
        Assertions.assertEquals(List.of("sh", "-c", "'/c/my tools/jbang' " + escaped),
                JBangSupport.getCommand("/c/my tools/jbang", args, true, false));
        Assertions.assertEquals(List.of("/bin/bash", "-c", "jbang " + escaped),
                JBangSupport.getCommand("jbang", args, true, true));
    }

    @Test
    public void shouldNotEscapeCommandForCmdAndUnix() {
        String args = "-Dname=\"my value\" run \"hello world\" 'a b' \"C:\\\\my dir\\\\\" $HOME C:\\";

        Assertions.assertEquals(List.of("cmd.exe", "/c", "jbang " + args),
                JBangSupport.getCommand("jbang", args, true, false));
        Assertions.assertEquals(List.of("sh", "-c", "jbang " + args),
                JBangSupport.getCommand("jbang", args, false, false));
    }

    @Test
    public void shouldRunExecutableWithCmd() throws IOException, InterruptedException {
        Assumptions.assumeTrue(ProcessLauncher.IS_OS_WINDOWS && !ProcessLauncher.IS_OS_CYGWIN);

        for (String directory : List.of("tools", "my tools", "my tools (x86) & more")) {
            String executable = createExecutable(directory, "jbang.cmd", "@echo off\r\necho [%*]\r\n").toString();

            for (String args : CMD_LINE_ARGS) {
                Assertions.assertEquals("[" + args + "]", run(JBangSupport.getCommand(executable, args, true, false)));
                Assertions.assertEquals("[" + args + "]", run(JBangSupport.getCommand("\"" + executable + "\"", args, true, false)));
            }
        }
    }

    @Test
    public void shouldRunExecutableWithShell() throws IOException, InterruptedException {
        Assumptions.assumeFalse(ProcessLauncher.IS_OS_WINDOWS);

        for (String directory : List.of("tools", "my tools", "my 'tools' & $more")) {
            Path executable = createExecutable(directory, "jbang", "#!/bin/sh\nprintf '[%s]' \"$@\"\n");
            Files.setPosixFilePermissions(executable, PosixFilePermissions.fromString("rwx------"));

            for (String args : CMD_LINE_ARGS) {
                // each argument is printed in brackets, the spaces in "hello world" and "my value" do not separate arguments
                String expected = "[" + args.replaceAll(" (?!world|value)", "][").replace("\"", "") + "]";
                Assertions.assertEquals(expected, run(JBangSupport.getCommand(executable.toString(), args, false, false)));
            }
        }
    }

    @Test
    public void shouldRunExecutableWithShellOnWindows() throws IOException, InterruptedException {
        Assumptions.assumeTrue(ProcessLauncher.IS_OS_WINDOWS && !ProcessLauncher.IS_OS_CYGWIN);
        Assumptions.assumeTrue(isShellAvailable(), "sh is not available");

        // shell arguments and the arguments that the executable receives
        Map<String, String> arguments = new LinkedHashMap<>();
        arguments.put("version", "[version]");
        arguments.put("run \"hello world\" last", "[run][hello world][last]");
        arguments.put("-Dname=\"value\" -Dother=\"my value\" run", "[-Dname=value][-Dother=my value][run]");
        arguments.put("-Ddir=\"C:\\tmp\\my dir\" run", "[-Ddir=C:\\tmp\\my dir][run]");
        arguments.put("\"\" 'a b' \"\"", "[][a b][]");
        arguments.put("\"C:\\\\my dir\\\\\" last", "[C:\\my dir\\][last]");
        arguments.put("\"\\\\\\\\server\\\\my share\"", "[\\\\server\\my share]");
        arguments.put("\"say \\\"hi\\\", it's\" last", "[say \"hi\", it's][last]");
        arguments.put("\"\\$HOME \\`id\\` \\\\\\$HOME\" '$HOME'", "[$HOME `id` \\$HOME][$HOME]");
        arguments.put("\"${UNKNOWN:-my} value\"", "[my value]");
        arguments.put("'{\"key\": \"my value\"}' \"* ?\"", "[{\"key\": \"my value\"}][* ?]");
        arguments.put("run C:\\\\tmp\\\\", "[run][C:\\tmp\\]");

        for (String directory : List.of("tools", "my tools", "my 'tools' & $more")) {
            String executable = createExecutable(directory, "jbang", "#!/bin/sh\nprintf '[%s]' \"$@\"\n")
                    .toString().replace('\\', '/');
            if (directory.equals("tools")) {
                // the shell must not read special characters in the path of the temporary directory
                executable = "\"" + executable + "\"";
            }

            for (Map.Entry<String, String> entry : arguments.entrySet()) {
                Assertions.assertEquals(entry.getValue(),
                        run(JBangSupport.getCommand(executable, entry.getKey(), true, false)), entry.getKey());
            }
        }
    }

    @Test
    public void shouldUnzipAllEntries() throws IOException {
        JBangSupport.unzip(createJBangZip(), tempDir);

        Path bin = tempDir.resolve("jbang/bin");
        Assertions.assertEquals("jbang.jar", Files.readString(bin.resolve("jbang.jar")));
        Assertions.assertEquals("jbang", Files.readString(bin.resolve("jbang")));
        Assertions.assertEquals("jbang.cmd", Files.readString(bin.resolve("jbang.cmd")));
        Assertions.assertEquals("jbang.ps1", Files.readString(bin.resolve("jbang.ps1")));
    }

    @Test
    public void shouldMakeScriptExecutableOnPosixFileSystem() throws IOException {
        Assumptions.assumeTrue(Files.getFileAttributeView(tempDir, PosixFileAttributeView.class) != null);

        JBangSupport.unzip(createJBangZip(), tempDir);

        Assertions.assertTrue(Files.getPosixFilePermissions(tempDir.resolve("jbang/bin/jbang"))
                .contains(PosixFilePermission.OWNER_EXECUTE));
    }

    @Test
    public void shouldDetectIncompleteInstallation() throws IOException {
        Path home = tempDir.resolve("jbang");
        Assertions.assertFalse(JBangSupport.isInstalled(home));

        Files.createDirectories(home.resolve("bin"));
        Files.createFile(home.resolve("bin/jbang.jar"));
        Assertions.assertFalse(JBangSupport.isInstalled(home));

        // repairs the incomplete installation
        JBangSupport.unzip(createJBangZip(), tempDir);
        Assertions.assertTrue(JBangSupport.isInstalled(home));
    }

    @Test
    public void shouldUsePowerShellWrapperOnWindows() {
        Path jbangHome = tempDir.resolve("jbang");

        Assertions.assertEquals(
                jbangHome.resolve("bin/jbang.ps1"),
                JBangSupport.getInstalledExecutable(jbangHome, true, false));
        Assertions.assertEquals(
                jbangHome.resolve("bin/jbang"),
                JBangSupport.getInstalledExecutable(jbangHome, true, true));
        Assertions.assertEquals(
                jbangHome.resolve("bin/jbang"),
                JBangSupport.getInstalledExecutable(jbangHome, false, false));
    }

    @Test
    public void shouldFallbackToLegacyCmdWrapperOnWindows() throws IOException {
        Path home = tempDir.resolve("jbang-legacy");
        Path bin = Files.createDirectories(home.resolve("bin"));
        Path cmd = Files.writeString(bin.resolve("jbang.cmd"), "cmd");

        Assertions.assertEquals(cmd, JBangSupport.getInstalledExecutable(home, true, false));
        Assertions.assertTrue(JBangSupport.isInstalled(home, true, false));
    }

    @Test
    public void shouldPreferPowerShellWrapperWhenBothWindowsWrappersExist() throws IOException {
        Path home = tempDir.resolve("jbang-both");
        Path bin = Files.createDirectories(home.resolve("bin"));
        Files.writeString(bin.resolve("jbang.cmd"), "cmd");
        Path ps1 = Files.writeString(bin.resolve("jbang.ps1"), "ps1");

        Assertions.assertEquals(ps1, JBangSupport.getInstalledExecutable(home, true, false));
    }

    @Test
    public void shouldBuildRawPowerShellCommandOnWindows() {
        Map<String, String> systemProperties = new LinkedHashMap<>();
        systemProperties.put("name", "my value");
        List<String> args = List.of("run", "hello world", "\"say \\\"hi\\\"\"");
        List<String> command = JBangSupport.getJBangCommand(
                "C:\\my tools\\jbang.ps1",
                systemProperties,
                List.of("C:\\my tools\\foo.jar"),
                args,
                true,
                false);

        assertPowerShellCommand(command,
                "$global:ProgressPreference = 'SilentlyContinue'; try { & 'C:\\my tools\\jbang.ps1' '\"-Dname=my value\"' '\"--cp=C:\\my tools\\foo.jar\"' 'run' '\"hello world\"' '\"say \"\"hi\"\"\"' } catch { [Console]::Error.WriteLine($_); $global:LASTEXITCODE = 1 } finally { if ($null -ne $LASTEXITCODE) { exit $LASTEXITCODE } else { exit 1 } }");
    }

    @Test
    public void shouldBuildPowerShellCommandForQuotedExecutablePath() {
        List<String> command = JBangSupport.getJBangCommand(
                "\"C:\\my tools\\jbang.ps1\"", Map.of(), List.of(), List.of("version"), true, false);

        assertPowerShellCommand(command,
                "$global:ProgressPreference = 'SilentlyContinue'; try { & 'C:\\my tools\\jbang.ps1' 'version' } catch { [Console]::Error.WriteLine($_); $global:LASTEXITCODE = 1 } finally { if ($null -ne $LASTEXITCODE) { exit $LASTEXITCODE } else { exit 1 } }");
    }

    @Test
    public void shouldEscapeSingleQuotesInPowerShellArguments() {
        List<String> command = JBangSupport.getJBangCommand(
                "C:\\tools\\jbang.ps1", Map.of(), List.of(), List.of("it's", "a 'quoted' arg"), true, false);

        assertPowerShellCommand(command,
                "$global:ProgressPreference = 'SilentlyContinue'; try { & 'C:\\tools\\jbang.ps1' 'it''s' '\"a ''quoted'' arg\"' } catch { [Console]::Error.WriteLine($_); $global:LASTEXITCODE = 1 } finally { if ($null -ne $LASTEXITCODE) { exit $LASTEXITCODE } else { exit 1 } }");
    }

    @Test
    public void shouldEncodeNativeArgumentsForPowerShell() {
        List<String> command = JBangSupport.getJBangCommand(
                "C:\\tools\\jbang.ps1", Map.of(), List.of(),
                List.of("{\"id\": 1}", "", "C:\\path with space\\", "it\u2019s done", "a\\\"b"), true, false);

        String wrapper = decodePowerShellCommand(command);

        Assertions.assertTrue(wrapper.contains("'\"{\"\"id\"\": 1}\"'"));
        Assertions.assertTrue(wrapper.contains("'\"\"'"));
        Assertions.assertTrue(wrapper.contains("'\"C:\\path with space\\\\\"'"));
        Assertions.assertTrue(wrapper.contains("'\"it\u2019\u2019s done\"'"));
        Assertions.assertTrue(wrapper.contains("'\"a\\\\\"\"b\"'"));
    }

    @Test
    public void shouldEscapeUnicodeQuotesInPowerShellArguments() {
        List<String> command = JBangSupport.getJBangCommand(
                "C:\\tools\\jbang.ps1", Map.of(), List.of(),
                List.of("\u2018x\u2019 \u201ay\u201b"), true, false);

        Assertions.assertTrue(decodePowerShellCommand(command)
                .contains("'\"\u2018\u2018x\u2019\u2019 \u201a\u201ay\u201b\u201b\"'"));
    }

    @Test
    public void shouldReportPowerShellScriptErrors() {
        List<String> command = JBangSupport.getJBangCommand(
                "C:\\tools\\jbang.ps1", Map.of(), List.of(), List.of("version"), true, false);

        Assertions.assertTrue(decodePowerShellCommand(command)
                .contains("catch { [Console]::Error.WriteLine($_); $global:LASTEXITCODE = 1 } finally {"));
    }

    @Test
    public void shouldPassNativeArgumentsThroughPowerShellOnWindows() throws Exception {
        Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().contains("win"));
        Path jbangScript = tempDir.resolve("jbang.ps1");
        Path argsJava = tempDir.resolve("Args.java");
        Files.writeString(argsJava, """
                public class Args {
                    public static void main(String[] args) {
                        for (int i = 0; i < args.length; i++) {
                            if (i == 3) {
                                System.out.println(i + ":" + args[i].equals("it’s done"));
                            } else {
                                System.out.println(i + ":" + args[i]);
                            }
                        }
                    }
                }
                """);
        String javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        Files.writeString(jbangScript, "& '" + javaExecutable.replace("'", "''") + "' '"
                + argsJava.toString().replace("'", "''") + "' @args" + System.lineSeparator());

        List<String> expectedArgs = List.of("{\"id\": 1}", "", "C:\\path with space\\", "it\u2019s done", "a\\\"b",
                "{\"msg\":\"hello world\"}");
        List<String> command = JBangSupport.getJBangCommand(
                jbangScript.toString(), Map.of(), List.of(), expectedArgs, true, false);

        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new ProcessAndOutput(process).waitFor();
        String lineSeparator = System.lineSeparator();
        Assertions.assertEquals("0:" + expectedArgs.get(0) + lineSeparator
                + "1:" + expectedArgs.get(1) + lineSeparator
                + "2:" + expectedArgs.get(2) + lineSeparator
                + "3:true" + lineSeparator
                + "4:" + expectedArgs.get(4) + lineSeparator
                + "5:" + expectedArgs.get(5) + lineSeparator, output);
    }

    @Test
    public void shouldPassQuotesToRealScriptOnWindows() throws Exception {
        Assumptions.assumeTrue(ProcessLauncher.IS_OS_WINDOWS && !ProcessLauncher.IS_OS_CYGWIN);
        JBangSupport jbang = JBangSupport.jbang();
        Path script = Files.writeString(tempDir.resolve("PrintArgs.java"), """
                public class PrintArgs {
                    public static void main(String[] args) {
                        System.out.println("[" + String.join("][", args) + "]");
                    }
                }
                """);

        String output = jbang.run(script.toString(), "{\"id\": 1}", "{\"msg\":\"hello world\"}", "a&b", "last").getOutput();

        Assertions.assertTrue(output.contains("[{\"id\": 1}][{\"msg\":\"hello world\"}][a&b][last]"), output);
    }

    @Test
    public void shouldUseCmdWrapperForQuotesInArguments() throws IOException {
        Path ps1 = createExecutable("both", "jbang.ps1", "ps1");
        Path cmd = createExecutable("both", "jbang.cmd", "cmd");

        List<String> command = JBangSupport.getJBangCommand(
                ps1.toString(), Map.of(), List.of(), List.of("run", "{\"a\":\"b&c\"}", "C:\\tmp"), true, false);
        Assertions.assertEquals("cmd.exe", command.get(0));
        Assertions.assertTrue(command.get(2).contains(cmd.toString()));
        Assertions.assertTrue(command.get(2).contains(" run \"{\"\"a\"\":\"\"b&c\"\"}\" C:\\tmp"), command.get(2));

        // no quotes in the value of the argument
        Assertions.assertEquals("powershell.exe", JBangSupport.getJBangCommand(
                ps1.toString(), Map.of(), List.of(), List.of("run", "\"hello world\""), true, false).get(0));
    }

    @Test
    public void shouldPassSpecialCharactersThroughShell() throws IOException, InterruptedException {
        Assumptions.assumeFalse(ProcessLauncher.IS_OS_WINDOWS);
        Path executable = createExecutable("tools", "jbang", "#!/bin/sh\nprintf '[%s]' \"$@\"\n");
        Files.setPosixFilePermissions(executable, PosixFilePermissions.fromString("rwx------"));

        List<String> args = List.of("<foo>Hello</foo>", "Hello;echo", "a&b", "{a,b}", "{\"a\":1,\"b\":2}",
                "$HOME", "`id`", "it's", "*", "a\\b", "foo=bar");
        Assertions.assertEquals("[" + String.join("][", args) + "]", run(JBangSupport.getJBangCommand(
                executable.toString(), Map.of(), List.of(), args, false, false)));
    }

    @Test
    public void shouldKeepCmdWrapperForConfiguredCommandScript() {
        Assertions.assertEquals(
                List.of("cmd.exe", "/c", "C:\\tools\\jbang.cmd version"),
                JBangSupport.getJBangCommand(
                        "C:\\tools\\jbang.cmd", Map.of(), List.of(), List.of("version"), true, false));
    }

    private static String decodePowerShellCommand(List<String> command) {
        return new String(Base64.getDecoder().decode(command.get(command.size() - 1)), StandardCharsets.UTF_16LE);
    }

    private static void assertPowerShellCommand(List<String> command, String expectedWrapper) {
        Assertions.assertEquals(
                List.of("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand"),
                command.subList(0, command.size() - 1));
        Assertions.assertEquals(expectedWrapper,
                new String(Base64.getDecoder().decode(command.get(command.size() - 1)), StandardCharsets.UTF_16LE));
    }

    private Path createExecutable(String directory, String name, String content) throws IOException {
        Path bin = Files.createDirectories(tempDir.resolve(directory));
        return Files.writeString(bin.resolve(name), content);
    }

    private static boolean isShellAvailable() throws InterruptedException {
        try {
            return new ProcessBuilder("sh", "-c", "exit 0").start().waitFor() == 0;
        } catch (IOException e) {
            return false;
        }
    }

    private static String run(List<String> command) throws IOException, InterruptedException {
        ProcessAndOutput result = new ProcessAndOutput(new ProcessBuilder(command).redirectErrorStream(true).start());
        return result.waitFor().trim();
    }

    /**
     * Creates archive with same entry order as the official JBang download.
     */
    private Path createJBangZip() throws IOException {
        Path zip = tempDir.resolve("jbang.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("jbang/"));
            out.putNextEntry(new ZipEntry("jbang/bin/"));
            for (String name : List.of("jbang.jar", "jbang", "jbang.cmd", "jbang.ps1")) {
                out.putNextEntry(new ZipEntry("jbang/bin/" + name));
                out.write(name.getBytes());
            }
        }
        return zip;
    }
}
