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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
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
    public void shouldUnzipAllEntries() throws IOException {
        JBangSupport.unzip(createJBangZip(), tempDir);

        Path bin = tempDir.resolve("jbang/bin");
        Assertions.assertEquals("jbang.jar", Files.readString(bin.resolve("jbang.jar")));
        Assertions.assertEquals("jbang", Files.readString(bin.resolve("jbang")));
        Assertions.assertEquals("jbang.cmd", Files.readString(bin.resolve("jbang.cmd")));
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

    /**
     * Creates archive with same entry order as the official JBang download.
     */
    private Path createJBangZip() throws IOException {
        Path zip = tempDir.resolve("jbang.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("jbang/"));
            out.putNextEntry(new ZipEntry("jbang/bin/"));
            for (String name : List.of("jbang.jar", "jbang", "jbang.cmd")) {
                out.putNextEntry(new ZipEntry("jbang/bin/" + name));
                out.write(name.getBytes());
            }
        }
        return zip;
    }
}
