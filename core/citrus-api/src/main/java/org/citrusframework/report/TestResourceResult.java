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

package org.citrusframework.report;

import org.citrusframework.TestResource;
import org.citrusframework.util.json.JsonNodeStringBuilder;
import org.citrusframework.util.json.JsonStringBuilder;
import org.citrusframework.util.yaml.YamlNodeStringBuilder;
import org.citrusframework.util.yaml.YamlStringBuilder;

import static java.util.Objects.nonNull;

/**
 * Report entry of a started integration or container.
 * The values of a resource are read when the entry is serialized, so the report shows the state of the resource at the time it is written.
 */
public class TestResourceResult {

    private static final int OUTPUT_TAIL_LINES = 20;

    private final TestResource resource;

    private final String name;
    private final String id;
    private final String status;
    private final String error;
    private final String path;

    private String outputFile;

    public TestResourceResult(TestResource resource, String path) {
        this.resource = resource;
        this.name = null;
        this.id = null;
        this.status = null;
        this.error = null;
        this.path = path;
    }

    public TestResourceResult(String name, String id, String status, String error, String outputFile, String path) {
        this.resource = null;
        this.name = name;
        this.id = id;
        this.status = status;
        this.error = error;
        this.outputFile = outputFile;
        this.path = path;
    }

    public TestResource getResource() {
        return resource;
    }

    public String getName() {
        return nonNull(resource) ? resource.getName() : name;
    }

    public String getId() {
        return nonNull(resource) ? resource.getId() : id;
    }

    public String getStatus() {
        return nonNull(resource) ? resource.getStatus() : status;
    }

    public String getError() {
        return nonNull(resource) ? resource.getError() : error;
    }

    public String getOutputFile() {
        return outputFile;
    }

    public void setOutputFile(String outputFile) {
        this.outputFile = outputFile;
    }

    public String getPath() {
        return path;
    }

    private String getOutputTail() {
        return nonNull(resource) ? resource.getOutputTail(OUTPUT_TAIL_LINES) : null;
    }

    public String toJson() {
        return toJson(ReportMasker.NONE);
    }

    /**
     * Writes the resource with values that the given masker has masked.
     */
    public String toJson(ReportMasker masker) {
        var builder = new JsonStringBuilder().withObject();

        addJsonProperty(builder, "name", masker.text(getName()));
        addJsonProperty(builder, "id", masker.text(getId()));
        addJsonProperty(builder, "status", masker.text(getStatus()));
        addJsonProperty(builder, "error", masker.text(getError()));
        addJsonProperty(builder, "outputTail", masker.output(getOutputTail()));
        addJsonProperty(builder, "outputFile", getOutputFile());
        addJsonProperty(builder, "path", getPath());

        return builder.closeObject().toString();
    }

    public String toYaml() {
        return toYaml(ReportMasker.NONE);
    }

    /**
     * Writes the resource with values that the given masker has masked.
     */
    public String toYaml(ReportMasker masker) {
        var builder = new YamlStringBuilder();

        addYamlProperty(builder, "name", masker.text(getName()));
        addYamlProperty(builder, "id", masker.text(getId()));
        addYamlProperty(builder, "status", masker.text(getStatus()));
        addYamlBlockProperty(builder, "error", masker.text(getError()));
        addYamlBlockProperty(builder, "outputTail", masker.output(getOutputTail()));
        addYamlProperty(builder, "outputFile", getOutputFile());
        if (nonNull(getPath())) {
            // same style as the path of the test action, so both paths are equal when the report is read
            builder.withPropertyEscaped("path", getPath());
        }

        return builder.toString();
    }

    private static void addJsonProperty(JsonNodeStringBuilder builder, String name, String value) {
        if (nonNull(value)) {
            builder.withPropertyEscaped(name, value);
        }
    }

    private static void addYamlProperty(YamlNodeStringBuilder builder, String name, String value) {
        if (nonNull(value)) {
            builder.withProperty(name, value);
        }
    }

    private static void addYamlBlockProperty(YamlNodeStringBuilder builder, String name, String value) {
        if (nonNull(value)) {
            builder.withPropertyBlockStyle(name, value);
        }
    }
}
