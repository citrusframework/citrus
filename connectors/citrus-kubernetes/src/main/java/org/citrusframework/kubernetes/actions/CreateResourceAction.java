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

package org.citrusframework.kubernetes.actions;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.citrusframework.api.actions.kubernetes.KubernetesResourceCreateActionBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;

public class CreateResourceAction extends AbstractKubernetesAction implements KubernetesAction {

    private final String content;
    private final Resource resource;
    private final String resourcePath;

    public CreateResourceAction(Builder builder) {
        super("create-resource", builder);
        this.content = builder.content;
        this.resource = builder.resource;
        this.resourcePath = builder.resourcePath;
    }

    public String getResourcePath() {
        return resourcePath;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void doExecute(TestContext context) {
        InputStream is;
        if (content != null) {
            is = new ByteArrayInputStream(context.replaceDynamicContentInString(content)
                    .getBytes(StandardCharsets.UTF_8));
        } else if (resource != null) {
            is = resolveContent(resource, context);
        } else if (resourcePath != null) {
            is = resolveContent(Resources.create(context.replaceDynamicContentInString(resourcePath)), context);
        } else {
            throw new CitrusRuntimeException("Missing proper Kubernetes resource content");
        }

        getKubernetesClient()
                 .load(is)
                 .inNamespace(namespace(context))
                 .createOrReplace();
    }

    private InputStream resolveContent(Resource resource, TestContext context) {
        try {
            String resolved = context.replaceDynamicContentInString(FileUtils.readToString(resource));
            return new ByteArrayInputStream(resolved.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to read Kubernetes resource content", e);
        }
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractKubernetesAction.Builder<CreateResourceAction, Builder>
            implements KubernetesResourceCreateActionBuilder<CreateResourceAction, Builder> {

        private String content;
        private Resource resource;
        private String resourcePath;

        @Override
        public Builder content(String content) {
            this.content = content;
            return this;
        }

        @Override
        public Builder resource(Resource resource) {
            this.resource = resource;
            return this;
        }

        @Override
        public Builder resource(String path) {
            this.resourcePath = path;
            return this;
        }

        @Override
        public CreateResourceAction doBuild() {
            return new CreateResourceAction(this);
        }
    }
}
