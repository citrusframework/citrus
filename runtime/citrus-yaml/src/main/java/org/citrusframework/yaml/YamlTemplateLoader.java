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

package org.citrusframework.yaml;

import java.io.IOException;

import org.citrusframework.api.container.TemplateLoader;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.Resource;
import org.citrusframework.util.FileUtils;
import org.citrusframework.yaml.container.Template;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

public class YamlTemplateLoader implements TemplateLoader<org.citrusframework.container.Template>, ReferenceResolverAware {

    private final Yaml yaml;

    private final CitrusYamlConstructor yamlConstructor;

    private ReferenceResolver referenceResolver;

    /**
     * Default constructor.
     */
    public YamlTemplateLoader() {
        yamlConstructor = new CitrusYamlConstructor(Template.class, new LoaderOptions());
        yaml = new Yaml(yamlConstructor);
    }

    @Override
    public org.citrusframework.container.Template load(String filePath) {
        try {
            Resource yamlSource = FileUtils.getFileResource(filePath);
            yamlConstructor.setSourceFilePath(filePath);
            Template template = yaml.load(FileUtils.readToString(yamlSource));
            template.setReferenceResolver(referenceResolver);
            return template.build();
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to load YAML template for source '" + filePath + "'", e);
        } catch (YAMLException e) {
            throw YamlErrorTranslator.translate(e);
        }
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    /**
     * Adds reference resolver in builder pattern style.
     * @param referenceResolver
     * @return
     */
    public YamlTemplateLoader withReferenceResolver(ReferenceResolver referenceResolver) {
        setReferenceResolver(referenceResolver);
        return this;
    }
}
