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

package org.citrusframework.spring.xml;

import org.citrusframework.Citrus;
import org.citrusframework.spring.CitrusSpringContextProvider;
import org.citrusframework.spring.SpringXmlTestLoader;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

class SpringXmlCoexistenceTest {

    @Test
    void shouldRunLegacyAndNewXmlTestsInTheSameSpringContext() {
        try (var parentContext = new AnnotationConfigApplicationContext(CitrusSpringConfig.class)) {
            Citrus citrus = Citrus.newInstance(new CitrusSpringContextProvider(parentContext));
            try {
                runTest(citrus, "LegacySpringXmlTest");
                runTest(citrus, "NewSpringXmlTest");
            } finally {
                citrus.close();
            }
        }
    }

    private void runTest(Citrus citrus, String testName) {
        var loader = new SpringXmlTestLoader();
        loader.setCitrus(citrus);
        loader.setTestClass(getClass());
        loader.setTestName(testName);
        loader.setPackageName(getClass().getPackageName());

        loader.load();

        assertThat(loader.getTestCase().getName()).isEqualTo(testName);
        assertThat(loader.getTestCase().getTestResult().isSuccess()).isTrue();
    }
}
