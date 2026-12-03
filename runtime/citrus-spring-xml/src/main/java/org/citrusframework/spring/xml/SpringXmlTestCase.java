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

import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.context.TestContext;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.springframework.context.ApplicationContext;

public class SpringXmlTestCase extends DefaultTestCase {

    private final ApplicationContext applicationContext;
    // Keep runtime bindings available to final actions after the execution scope exits.
    private final SimpleReferenceResolver localRegistry = new SimpleReferenceResolver();
    private ReferenceResolver scopedResolver;

    public SpringXmlTestCase(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void doExecute(TestContext context) {
        withScopedReferenceResolver(context, () -> super.doExecute(context));
    }

    @Override
    public void start(TestContext context) {
        withScopedReferenceResolver(context, () -> super.start(context));
    }

    @Override
    public void finish(TestContext context) {
        withScopedReferenceResolver(context, () -> super.finish(context));
    }

    private void withScopedReferenceResolver(TestContext context, Runnable action) {
        ReferenceResolver original = context.getReferenceResolver();
        if (scopedResolver != null && original == scopedResolver) {
            action.run();
            return;
        }

        ReferenceResolver previousScope = scopedResolver;
        scopedResolver = SpringXmlBeanSupport.createReferenceResolver(applicationContext, original, localRegistry);
        context.setReferenceResolver(scopedResolver);
        try {
            action.run();
        } finally {
            context.setReferenceResolver(original);
            scopedResolver = previousScope;
        }
    }
}
