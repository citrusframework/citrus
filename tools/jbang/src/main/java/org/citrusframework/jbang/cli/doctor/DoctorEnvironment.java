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

import java.nio.file.Path;
import java.util.Map;

import org.citrusframework.CitrusVersion;
import org.citrusframework.jbang.cli.version.JBangVersion;

public record DoctorEnvironment(int javaFeatureVersion, String javaVersion, String javaVendor, String jbangVersion,
        String citrusVersion, Map<String, String> variables, Path tempDir, Path homeDir) {

    public DoctorEnvironment {
        variables = Map.copyOf(variables);
    }

    public static DoctorEnvironment system() {
        return new DoctorEnvironment(
                Runtime.version().feature(),
                System.getProperty("java.version"),
                System.getProperty("java.vendor"),
                JBangVersion.detect(),
                CitrusVersion.version(),
                System.getenv(),
                Path.of(System.getProperty("java.io.tmpdir")),
                Path.of(System.getProperty("user.home")));
    }
}
