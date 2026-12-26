///usr/bin/env jbang "$0" "$@" ; exit $?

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

//JAVA 21+
//REPOS mavenlocal,mavencentral
//DEPS org.citrusframework:citrus-bom:${citrus.jbang.version:5.3.0-SNAPSHOT}@pom
//DEPS org.citrusframework:citrus-jbang:${citrus.jbang.version:5.3.0-SNAPSHOT}
package main;

/**
 * Main to run CitrusJBang
 */
public class CitrusJBang {

    public static void main(String... args) throws ReflectiveOperationException {
        findMainClass().getMethod("run", String[].class).invoke(null, (Object) args);
    }

    private static Class<?> findMainClass() throws ClassNotFoundException {
        try {
            return Class.forName("org.citrusframework.jbang.cli.CitrusJBangMain");
        } catch (ClassNotFoundException e) {
            return Class.forName("org.citrusframework.jbang.CitrusJBangMain");
        }
    }
}
