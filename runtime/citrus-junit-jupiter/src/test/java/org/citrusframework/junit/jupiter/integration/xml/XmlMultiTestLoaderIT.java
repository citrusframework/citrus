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

package org.citrusframework.junit.jupiter.integration.xml;

import java.util.stream.Stream;

import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.junit.jupiter.CitrusTestFactory;
import org.citrusframework.junit.jupiter.CitrusTestFactorySupport;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;

/**
 * Runs an XML file holding several tests through the JUnit Jupiter host runners.
 */
@CitrusSupport
public class XmlMultiTestLoaderIT {

    @Test
    @CitrusTestSource(type = TestLoader.XML, sources = { "classpath:org/citrusframework/xml/multi/orders.citrus.it.xml" })
    void multiTestFile_IT() {
    }

    @Test
    @CitrusTestSource(type = TestLoader.XML, sources = {
            "classpath:org/citrusframework/xml/actions/echo.citrus.it.xml",
            "classpath:org/citrusframework/xml/multi/orders.citrus.it.xml" })
    void severalSourcesWithMultiTestFile_IT() {
    }

    @CitrusTestFactory
    public Stream<DynamicNode> packageScanNodes_IT() {
        return CitrusTestFactorySupport.xml().packageScanNodes("org.citrusframework.xml.multi");
    }

    @CitrusTestFactory
    public Stream<DynamicNode> dynamicNodes_IT() {
        return CitrusTestFactorySupport.xml().dynamicNodes("org.citrusframework.xml.multi", "orders.citrus.it");
    }
}
