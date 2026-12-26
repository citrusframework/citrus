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

// Invoker sets basedir to the script directory, <fixture>/../../../src/it.
def fixture = basedir.parentFile.parentFile.parentFile.parentFile.parentFile
def log = new File(fixture, "build.log").getText("UTF-8")
assert log.contains(":lint (")
if (fixture.name.endsWith("-skip")) {
    assert new File(fixture, "target/test-classes/Probe.class").isFile()
    assert !log.contains("Validating Citrus DSL semantics")
} else {
    assert log.contains("Analyzing 1 YAML and 0 XML test files")
    if (fixture.name == "lint-invalid") {
        assert log.contains("OrderTest.citrus.yaml:")
        assert log.contains("[variable-undefined]")
        assert log.contains("1 errors, 0 warnings")
    } else {
        assert log.contains("0 errors, 0 warnings")
    }
}
return true
