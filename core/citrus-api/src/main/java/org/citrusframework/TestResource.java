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

package org.citrusframework;

/**
 * A started integration or container that a test action exposes to the test report.
 * <p>
 * Every method may be called when the report is written and must never throw.
 */
public interface TestResource {

    enum Kind { INTEGRATION, CONTAINER }

    Kind getKind();

    String getName();

    String getId();

    String getStatus();

    String getError();

    String getOutputTail(int lines);

    String getOutput();
}
