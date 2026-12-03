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

package org.citrusframework.dsl.schema;

import java.util.List;

import org.citrusframework.api.yaml.SchemaProperty;

/**
 * Schema of the test suite root of a multi-test file. It holds the shared hooks and the tests of the file.
 */
public class TestSuite {

    @SchemaProperty(description = "The test suite name. Optional, then the file name is used.")
    public void setName(String name) {
    }

    @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:metaData" ) },
            description = "The test suite description.")
    public void setDescription(String description) {
    }

    @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:hooks" ) },
            description = "Test actions that run once before the first test of a multi-test file.")
    public void setBeforeAll(List<TestActions> actions) {
    }

    @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:hooks" ) },
            description = "Test actions that run at the start of every test of a multi-test file.")
    public void setBeforeEach(List<TestActions> actions) {
    }

    @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:hooks" ) },
            description = "Test actions that run at the end of every test of a multi-test file.")
    public void setAfterEach(List<TestActions> actions) {
    }

    @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:hooks" ) },
            description = "Test actions that run once after the last test of a multi-test file.")
    public void setAfterAll(List<TestActions> actions) {
    }

    @SchemaProperty(
            required = true,
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:tests" ) },
            description = "The tests of a multi-test file. They share setup and teardown through the file hooks.")
    public void setTests(List<TestEntry> tests) {
    }
}
