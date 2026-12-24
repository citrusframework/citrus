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

package org.citrusframework.mvn.plugin;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintRunner;
import org.citrusframework.lint.report.TextReport;

/** Validate Citrus YAML and XML tests without running them. */
@Mojo(name = "lint", defaultPhase = LifecyclePhase.TEST_COMPILE)
public class LintMojo extends AbstractMojo {
    @Parameter(defaultValue = "${project.basedir}", readonly = true, required = true)
    File basedir;

    /** Files or directories to analyze. Defaults to src/test/resources. */
    @Parameter
    List<String> sources = List.of();

    /** Additional local directories for template resolution. */
    @Parameter
    List<String> resourceRoots = List.of();

    /** Variables supplied at runtime. */
    @Parameter
    List<String> externalVariables = List.of();

    /** Endpoint names supplied at runtime. */
    @Parameter
    List<String> externalEndpoints = List.of();

    @Parameter(property = "citrus.plugin.skip", defaultValue = "false")
    boolean pluginSkip;

    @Parameter(property = "citrus.lint.skip", defaultValue = "false")
    boolean lintSkip;

    @Parameter(property = "citrus.lint.failOnError", defaultValue = "true")
    boolean failOnError = true;

    @Parameter(property = "citrus.lint.failOnWarning", defaultValue = "false")
    boolean failOnWarning;

    @Override
    public void execute() throws MojoFailureException, MojoExecutionException {
        if (pluginSkip || lintSkip) {
            return;
        }

        LintRequest request;
        try {
            request = new LintRequest(basedir.toPath(), sources.stream().map(Path::of).toList(),
                    resourceRoots.stream().map(Path::of).toList(), externalVariables, externalEndpoints,
                    failOnError, failOnWarning);
        } catch (InvalidPathException e) {
            throw new MojoExecutionException("Invalid Citrus lint path", e);
        }

        var result = new LintRunner().run(request);
        for (var line : TextReport.lines(result)) {
            switch (line.level()) {
                case INFO -> getLog().info(line.text());
                case WARN -> getLog().warn(line.text());
                case ERROR -> getLog().error(line.text());
            }
        }
        switch (result.outcome()) {
            case FINDINGS -> throw new MojoFailureException("Citrus lint found issues");
            case INCOMPLETE -> throw new MojoExecutionException("Citrus lint could not complete");
            case PASS -> { }
        }
    }
}
