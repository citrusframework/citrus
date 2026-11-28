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

package org.citrusframework.testng.integration.actions;

import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.citrusframework.testng.integration.util.InvocationDummy;
import org.citrusframework.testng.spring.TestNGCitrusSpringSupport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.testng.annotations.Test;

/**
 * @since 2008
 */
@ContextConfiguration(classes = {CitrusSpringConfig.class, JavaActionIT.JavaActionConfig.class})
public class JavaActionIT extends TestNGCitrusSpringSupport {
    @Test
    @CitrusTestSource(type = TestLoader.XML)
    public void JavaActionIT() {}

    @Configuration
    public static class JavaActionConfig {
        @Bean
        public InvocationDummy invocationDummy() {
            return new InvocationDummy();
        }
    }
}
