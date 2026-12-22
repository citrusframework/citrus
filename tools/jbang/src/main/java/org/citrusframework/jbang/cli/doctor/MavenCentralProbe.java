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

@FunctionalInterface
public interface MavenCentralProbe {

    Result probe(String gav, boolean useSnapshots) throws Exception;

    record Result(boolean resolved, boolean directlyReachable) {

        public static Result ok() {
            return new Result(true, true);
        }

        public static Result resolvedIndirectly() {
            return new Result(true, false);
        }

        public static Result unresolved() {
            return new Result(false, false);
        }
    }
}
