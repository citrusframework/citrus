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

package org.citrusframework.junit.integration;

import org.citrusframework.junit.ShouldFailGroup;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.junit.JUnit4CitrusSupport;
import org.junit.Test;
import org.junit.experimental.categories.Category;

/**
 * @since 2.2
 */
@SuppressWarnings("squid:S2699")
public class JUnit4XmlIT extends JUnit4CitrusSupport {

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = "EchoActionJUnit4IT")
    public void JUnit4Xml_1_IT() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = "SampleIT")
    public void JUnit4Xml_2_IT() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, name = { "EchoActionIT", "FailActionIT", "CreateVariablesIT" }, packageName = "org.citrusframework.junit.integration.actions")
    public void JUnit4Xml_3_IT() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, packageScan = "org.citrusframework.junit.integration.simple")
    public void JUnit4Xml_4_IT() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, sources = "classpath:org/citrusframework/junit/integration/actions/CreateVariablesIT.xml")
    public void JUnit4Xml_5_IT() {
    }

    @Test
    @Category( ShouldFailGroup.class )
    @CitrusTestSource(type = TestLoader.XML, name = "FailJUnit4IT")
    public void JUnit4Xml_6_IT() {
    }
}
