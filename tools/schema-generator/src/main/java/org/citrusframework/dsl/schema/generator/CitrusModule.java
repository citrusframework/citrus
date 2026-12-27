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

package org.citrusframework.dsl.schema.generator;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.fasterxml.classmate.AnnotationConfiguration;
import com.fasterxml.classmate.ResolvedType;
import com.fasterxml.classmate.members.ResolvedMethod;
import com.github.victools.jsonschema.generator.CustomDefinition;
import com.github.victools.jsonschema.generator.CustomDefinitionProviderV2;
import com.github.victools.jsonschema.generator.MemberScope;
import com.github.victools.jsonschema.generator.MethodScope;
import com.github.victools.jsonschema.generator.Module;
import com.github.victools.jsonschema.generator.SchemaGenerationContext;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfig;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfigBuilder;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfigPart;
import com.github.victools.jsonschema.generator.SchemaGeneratorGeneralConfigPart;
import com.github.victools.jsonschema.generator.SchemaKeyword;
import com.github.victools.jsonschema.generator.TypeContext;
import com.github.victools.jsonschema.generator.TypeScope;
import com.github.victools.jsonschema.generator.impl.module.InlineSchemaModule;
import com.github.victools.jsonschema.generator.impl.DefinitionKey;
import com.github.victools.jsonschema.generator.naming.CleanSchemaDefinitionNamingStrategy;
import com.github.victools.jsonschema.generator.naming.DefaultSchemaDefinitionNamingStrategy;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.api.yaml.ExamplesProvider;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.dsl.schema.Catalog;
import org.citrusframework.dsl.schema.TestActions;
import org.citrusframework.util.StringUtils;
import org.citrusframework.yaml.actions.ApplyTemplate;
import org.citrusframework.yaml.actions.Receive;
import org.citrusframework.yaml.actions.script.ScriptDefinitionType;
import org.citrusframework.yaml.container.Template;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.BooleanNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Custom Json schema generator module that produces the schema based on annotated setter methods.
 * Uses schema property annotations as base for schema property information.
 * Uses virtual getter methods to align with the Json schema generator capabilities.
 */
public class CitrusModule implements Module {

    private Predicate<SchemaProperty> ignoreFilter = schema -> false;
    private boolean addMetaData = true;

    private final AtomicBoolean blocked = new AtomicBoolean(false);
    private final InlineSchemaModule inlineSchemaModule = new InlineSchemaModule();
    private final CustomDefinitionProviderV2 customDefinitionProvider = this::resolveCustomDefinition;
    private final ThreadLocal<Set<Class<?>>> generatingRecursiveTypes = ThreadLocal.withInitial(HashSet::new);

    @Override
    public void applyToConfigBuilder(SchemaGeneratorConfigBuilder schemaGeneratorConfigBuilder) {
        applyToConfigPart(schemaGeneratorConfigBuilder.forTypesInGeneral());
        applyToConfigPart(schemaGeneratorConfigBuilder.forFields());
        applyToConfigPart(schemaGeneratorConfigBuilder.forMethods());
    }

    private final Map<String, List<Class<?>>> definitionTypes = new java.util.LinkedHashMap<>();

    Map<String, List<Class<?>>> getDefinitionTypes() {
        return definitionTypes;
    }

    private void applyToConfigPart(SchemaGeneratorGeneralConfigPart configPart) {
        configPart
                .withAdditionalPropertiesResolver(this::resolveAdditionalProperties)
                .withTypeAttributeOverride(this::resolveTypeAttribute)
                .withDefinitionNamingStrategy(new CleanSchemaDefinitionNamingStrategy(
                        new DefaultSchemaDefinitionNamingStrategy() {
                            @Override
                            public String getDefinitionNameForKey(DefinitionKey key, SchemaGenerationContext context) {
                                Class<?> type = key.getType().getErasedType();
                                SchemaType schemaType = type.getAnnotation(SchemaType.class);
                                String name;
                                if (schemaType != null && !schemaType.name().isEmpty()) {
                                    name = schemaType.name();
                                } else {
                                    name = super.getDefinitionNameForKey(key, context);
                                }
                                definitionTypes.computeIfAbsent(name, k -> new ArrayList<>()).add(type);
                                return name;
                            }
                        }, it -> it))
                .withCustomDefinitionProvider(customDefinitionProvider);
    }

    private static final Map<String, String> EXTERNAL_TYPE_DESCRIPTIONS = Map.of(
            "org.springframework.http.HttpStatus", "HTTP response status code.",
            "org.springframework.web.bind.annotation.RequestMethod", "HTTP request method."
    );

    static String resolveTypeDescription(Class<?> type) {
        SchemaType schemaType = type.getAnnotation(SchemaType.class);
        if (schemaType != null && !schemaType.description().isEmpty()) {
            return ensureTrailingPeriod(schemaType.description());
        }

        String externalDescription = EXTERNAL_TYPE_DESCRIPTIONS.get(type.getName());
        if (externalDescription != null) {
            return externalDescription;
        }

        return null;
    }

    private void resolveTypeAttribute(ObjectNode schemaNode, TypeScope scope, SchemaGenerationContext schemaGenerationContext) {
        if (scope.getType().getErasedType() == ApplyTemplate.class) {
            ArrayNode alternatives = schemaNode.putArray("anyOf");
            alternatives.addObject().putArray("required").add("name");
            alternatives.addObject().putArray("required").add("file");
        }

        SchemaType schemaType = scope.getContext().getTypeAnnotationConsideringHierarchy(scope.getType(), SchemaType.class);
        if (schemaType == null) {
            return;
        }

        if (schemaType.oneOf().length > 0) {
            ArrayNode anyOf = schemaNode.withArray(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_ANYOF));
            if (anyOf.isEmpty()) {
                ArrayNode oneOf = anyOf.addObject().withArray(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_ONEOF));
                for (String oneOfItem : schemaType.oneOf()) {
                    JsonNode original = schemaNode.get(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_PROPERTIES)).get(oneOfItem);

                    ObjectNode itemNode = oneOf.addObject();
                    if (original != null) {
                        String type = Optional.ofNullable(original.findValue(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_TYPE)))
                                .map(JsonNode::asString)
                                .orElse("object");
                        if (type.equals("object")) {
                            itemNode.put(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_TYPE), "object");
                            ObjectNode propertyNode = itemNode.withObject(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_PROPERTIES));
                            propertyNode.set(oneOfItem, original);

                            // remove schema details from old item node, but keep human-readable metadata as an empty element.
                            // This is required to pass the additionalProperties=false check while preserving catalog descriptions.
                            ObjectNode placeholder = ((ObjectNode) schemaNode.get(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_PROPERTIES)))
                                    .putObject(oneOfItem);
                            copyPropertyMetadata(original, placeholder,
                                    schemaGenerationContext.getKeyword(SchemaKeyword.TAG_TITLE),
                                    schemaGenerationContext.getKeyword(SchemaKeyword.TAG_DESCRIPTION),
                                    "$comment");
                        }
                    }

                    itemNode.withArray(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_REQUIRED)).add(oneOfItem);
                }

                // Add the inversion of the required oneOf elements, allows users to not specify any of the oneOf listed elements
                ObjectNode not = oneOf.addObject().withObject(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_NOT));
                ArrayNode notAnyOf = not.withArray(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_ANYOF));
                for (String oneOfItem : schemaType.oneOf()) {
                    ObjectNode itemNode = notAnyOf.addObject();
                    itemNode.withArray(schemaGenerationContext.getKeyword(SchemaKeyword.TAG_REQUIRED)).add(oneOfItem);
                }
            }
        }
    }

    private JsonNode resolveAdditionalProperties(TypeScope scope, SchemaGenerationContext schemaGenerationContext) {
        if (scope.getType().toString().startsWith("java.util.Map")) {
            return BooleanNode.TRUE;
        }

        if (scope.getType().getErasedType().equals(TestActionBuilder.class)) {
            return BooleanNode.TRUE;
        }

        return null;
    }

    private CustomDefinition resolveCustomDefinition(ResolvedType resolvedType, SchemaGenerationContext schemaGenerationContext) {
        Class<?> recursiveType = resolvedType.getErasedType();
        if (isSelfReferencingSchemaType(recursiveType)) {
            Set<Class<?>> generatingTypes = generatingRecursiveTypes.get();
            if (generatingTypes.contains(recursiveType)) {
                return new CustomDefinition(JsonNodeFactory.instance.objectNode(),
                        CustomDefinition.DefinitionType.ALWAYS_REF, CustomDefinition.AttributeInclusion.YES);
            }

            generatingTypes.add(recursiveType);
            try {
                ObjectNode definition = schemaGenerationContext.createStandardDefinition(resolvedType, customDefinitionProvider);
                return new CustomDefinition(definition,
                        CustomDefinition.DefinitionType.ALWAYS_REF, CustomDefinition.AttributeInclusion.YES);
            } finally {
                generatingTypes.remove(recursiveType);
                if (generatingTypes.isEmpty()) {
                    generatingRecursiveTypes.remove();
                }
            }
        }

        if (blocked.compareAndSet(true, false)) {
            // avoid circular schema reference
            return null;
        }

        if (resolvedType.toString().startsWith("java.util.Map") ||
                resolvedType.getErasedType() == ScriptDefinitionType.class ||
                resolvedType.toString().endsWith("BrowserBuilder") ||
                resolvedType.toString().endsWith("EndpointBuilder") ||
                resolvedType.toString().endsWith("EndpointsBuilder") ||
                resolvedType.toString().endsWith("ClientBuilder") ||
                resolvedType.toString().endsWith("ServerBuilder")) {
            blocked.set(true);
            return inlineSchemaModule.provideCustomSchemaDefinition(resolvedType, schemaGenerationContext);
        }

        return null;
    }

    private static boolean isSelfReferencingSchemaType(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(SchemaProperty.class) && method.getParameterCount() == 1)
                .anyMatch(method -> method.getParameterTypes()[0].equals(type));
    }

    private static void copyPropertyMetadata(JsonNode source, ObjectNode target, String... keys) {
        for (String key : keys) {
            JsonNode value = source.get(key);
            if (value != null && !value.isNull() && !(value.isString() && value.asString().isBlank())) {
                target.set(key, value);
            }
        }
    }

    private void applyToConfigPart(SchemaGeneratorConfigPart<?> configPart){
        configPart
                .withTitleResolver(this::resolveTitle)
                .withDescriptionResolver(this::resolveDescription)
                .withStringFormatResolver(this::resolveFormat)
                .withDefaultResolver(this::resolveDefault)
                .withRequiredCheck(this::resolveRequired)
                .withIgnoreCheck(this::resolveIgnore)
                .withInstanceAttributeOverride(this::resolveMetadata)
                .withNumberMultipleOfResolver(this::resolveNumberMultipleOf)
                .withNumberInclusiveMinimumResolver(this::resolveMinimum)
                .withNumberInclusiveMaximumResolver(this::resolveMaximum)
                .withNumberExclusiveMinimumResolver(this::resolveMinimumExclusive)
                .withNumberExclusiveMaximumResolver(this::resolveMaximumExclusive)
                .withStringMinLengthResolver(this::resolveMinLength)
                .withStringMaxLengthResolver(this::resolveMaxLength)
                .withStringPatternResolver(this::resolvePattern);
    }

    private String resolveTitle(MemberScope<?, ?> member){
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::title)
                .filter(title -> !title.isEmpty())
                .orElseGet(() -> StringUtils.convertFirstCharToUpperCase(member.getName()));
    }

    private String resolveDescription(MemberScope<?, ?> member){
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::description)
                .filter(description -> !description.isEmpty())
                .map(CitrusModule::ensureTrailingPeriod)
                .orElse(null);
    }

    static String ensureTrailingPeriod(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return text.endsWith(".") ? text : text + ".";
    }

    private String resolveFormat(MemberScope<?, ?> member){
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::format)
                .filter(typeFormat -> !SchemaProperty.TypeFormat.NONE.equals(typeFormat))
                .map(SchemaProperty.TypeFormat::toString)
                .orElse(null);
    }

    private Object resolveDefault(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::defaultValue)
                .filter(defaultValue -> !defaultValue.isEmpty())
                .map(defaultValue -> parseDefault(defaultValue, member.getType()))
                .orElse(null);
    }

    private static Object parseDefault(String defaultValue, ResolvedType type) {
        Class<?> erasedType = type.getErasedType();
        if (erasedType == boolean.class || erasedType == Boolean.class) {
            return Boolean.parseBoolean(defaultValue);
        }
        if (erasedType == int.class || erasedType == Integer.class) {
            try {
                return Integer.parseInt(defaultValue);
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        if (erasedType == long.class || erasedType == Long.class) {
            try {
                return Long.parseLong(defaultValue);
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        if (erasedType == double.class || erasedType == Double.class
                || erasedType == float.class || erasedType == Float.class) {
            try {
                return Double.parseDouble(defaultValue);
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private boolean resolveRequired(MemberScope<?, ?> member) {
        Class<?> owner = member.getDeclaringType().getErasedType();
        if ((owner == ApplyTemplate.class && "name".equals(member.getName()))
                || (owner == Receive.class && "message".equals(member.getName()))
                || (owner == Template.Parameter.class && "value".equals(member.getName()))) {
            return false;
        }

        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::required)
                .orElse(Boolean.FALSE);
    }

    private boolean resolveIgnore(MemberScope<?, ?> member) {
        // The YAML loader also accepts setValue as an alias for setContent.
        if (member.getDeclaringType().getErasedType() == ScriptDefinitionType.class && "value".equals(member.getName())) {
            return false;
        }
        return this.getSchemaPropertyAnnotation(member)
                .map(schema -> schema.ignore() || ignoreFilter.test(schema))
                .orElse(Boolean.TRUE);
    }

    protected void resolveMetadata(ObjectNode jsonSchemaAttributesNode, MemberScope<?, ?> member, SchemaGenerationContext context) {
        if (addMetaData) {
            List<String> comments = new ArrayList<>();
            this.getSchemaPropertyAnnotation(member)
                    .map(SchemaProperty::metadata)
                    .ifPresent(metaData -> Stream.of(metaData)
                            .filter(data -> !data.key().isEmpty())
                            .filter(data -> !data.value().isEmpty())
                            .forEach(data -> {
                                if ("$comment".equals(data.key())) {
                                    comments.add(data.value());
                                } else {
                                    jsonSchemaAttributesNode.put(data.key(), data.value());
                                }
                            }));

            this.getSchemaPropertyAnnotation(member)
                    .map(SchemaProperty::advanced)
                    .filter(advanced -> advanced)
                    .ifPresent(advanced -> comments.add("group:advanced"));

            if (!comments.isEmpty()) {
                jsonSchemaAttributesNode.put("$comment", String.join(",", comments));
            }
        }

        this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::position)
                .filter(position -> position >= 0)
                .ifPresent(position -> jsonSchemaAttributesNode.put("x-position", position));

        Set<String> examples = new HashSet<>();
        this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::examples)
                .map(Arrays::asList)
                .ifPresent(examples::addAll);

        this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::examplesProvider)
                .ifPresent(providerType -> {
                    try {
                        ExamplesProvider provider = providerType.getDeclaredConstructor().newInstance();
                        examples.addAll(provider.get());
                    } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                             NoSuchMethodException ignored) {
                    }
                });

        if (!examples.isEmpty()) {
            ArrayNode examplesNode = jsonSchemaAttributesNode.putArray("examples");
            examples.stream().sorted().forEach(examplesNode::add);
        }
    }

    protected BigDecimal resolveNumberMultipleOf(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::multipleOf)
                .filter(multipleOf -> multipleOf != 0)
                .map(BigDecimal::new)
                .orElse(null);
    }

    protected BigDecimal resolveMinimum(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .filter(jsonSchema -> !jsonSchema.exclusiveMin())
                .map(SchemaProperty::min)
                .filter(min -> min != Double.MIN_VALUE)
                .map(BigDecimal::new)
                .orElse(null);
    }

    protected BigDecimal resolveMaximum(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .filter(jsonSchema -> !jsonSchema.exclusiveMax())
                .map(SchemaProperty::max)
                .filter(max -> max != Double.MAX_VALUE)
                .map(BigDecimal::new)
                .orElse(null);
    }

    protected BigDecimal resolveMinimumExclusive(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .filter(SchemaProperty::exclusiveMin)
                .map(SchemaProperty::min)
                .filter(min -> min != Double.MIN_VALUE)
                .map(BigDecimal::new)
                .orElse(null);
    }

    protected BigDecimal resolveMaximumExclusive(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .filter(SchemaProperty::exclusiveMax)
                .map(SchemaProperty::max)
                .filter(max -> max != Double.MAX_VALUE)
                .map(BigDecimal::new)
                .orElse(null);
    }

    protected Integer resolveMinLength(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::minLength)
                .filter(minLength -> minLength > 0)
                .orElse(null);
    }

    protected Integer resolveMaxLength(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::maxLength)
                .filter(maxLength -> maxLength != Integer.MAX_VALUE)
                .orElse(null);
    }

    protected String resolvePattern(MemberScope<?, ?> member) {
        return this.getSchemaPropertyAnnotation(member)
                .map(SchemaProperty::pattern)
                .filter(pattern -> !pattern.isEmpty())
                .orElse(null);
    }

    /**
     * Retrieves the annotation instance of the given type, either from the field itself or (if not present) from its getter.
     */
    protected Optional<SchemaProperty> getSchemaPropertyAnnotation(MemberScope<?, ?> member) {
        return Optional.ofNullable(member.getAnnotation(SchemaProperty.class));
    }

    /**
     * Adds additional filter on the property schema annotation.
     */
    public CitrusModule withIgnoreFilter(Predicate<SchemaProperty> filter) {
        this.ignoreFilter = filter;
        return this;
    }

    /**
     * Enable/disable property metadata (e.g. property group information).
     */
    public CitrusModule withMetaData(boolean addMetaData) {
        this.addMetaData = addMetaData;
        return this;
    }

    /**
     * Special type context wrapper makes sure to create method scope wrapper implementations.
     */
    protected static class TypeContextWrapper extends TypeContext {

        private Catalog catalog;

        public TypeContextWrapper(AnnotationConfiguration annotationConfig, SchemaGeneratorConfig generatorConfig) {
            super(annotationConfig, generatorConfig);
        }

        public TypeContextWrapper withCatalog(Catalog catalog) {
            this.catalog = catalog;
            return this;
        }

        public Catalog getCatalog() {
            return catalog;
        }

        @Override
        public MethodScope createMethodScope(ResolvedMethod method, MemberScope.DeclarationDetails declarationDetails) {
            // Use the same aggregate action definitions as the test root instead of the runtime supplier.
            if (method.getDeclaringType().getErasedType() == Template.class && "setActions".equals(method.getName())) {
                return new MethodScopeWrapper(method, declarationDetails, this, resolve(List.class, TestActions.class), "actions");
            }
            return new CitrusModule.MethodScopeWrapper(method, declarationDetails, this);
        }
    }

    /**
     * Special method scope wrapper that converts setter methods used in YAML to virtual getter methods.
     * Uses the first method argument od the setter as a return type value for the virtual getter.
     * Makes sure to emulate getter behavior when providing method arguments count and return type.
     */
    protected static class MethodScopeWrapper extends MethodScope {

        private final String propertyName;
        private final ResolvedType propertyType;
        private final ResolvedType overrideType;
        private final String overrideName;
        private final TypeContextWrapper typeContext;
        private final SchemaProperty schema;

        protected MethodScopeWrapper(ResolvedMethod method, MemberScope.DeclarationDetails declarationDetails, TypeContextWrapper context) {
            this(method, declarationDetails, context, method.getArgumentType(0), resolvePropertyName(method));
        }

        protected MethodScopeWrapper(ResolvedMethod method, MemberScope.DeclarationDetails declarationDetails, TypeContextWrapper context,
                                     ResolvedType propertyType, String propertyName) {
            this(method, declarationDetails, context, propertyType, propertyName, null, null);
        }

        protected MethodScopeWrapper(ResolvedMethod method, MemberScope.DeclarationDetails declarationDetails, TypeContextWrapper context,
                                     ResolvedType propertyType, String propertyName, ResolvedType overrideType, String overrideName) {
            super(method, declarationDetails, null, context);
            this.propertyName = propertyName;
            this.propertyType = propertyType;
            this.overrideType = overrideType;
            this.overrideName = overrideName;
            this.typeContext = context;

            this.schema = method.getAnnotations().asList().stream()
                        .filter(SchemaProperty.class::isInstance)
                        .map(SchemaProperty.class::cast)
                        .findFirst()
                        .orElse(null);

            if (typeContext.getCatalog() != null && schema != null && schema.kind() != SchemaProperty.Kind.PROPERTY) {
                typeContext.getCatalog().add(new Catalog.CatalogItem(propertyName, propertyType.getErasedType(), schema));
            }
        }

        @Override
        @SuppressWarnings("unchecked")
        public <A extends Annotation> A getAnnotation(Class<A> annotationClass) {
            if (annotationClass == SchemaProperty.class) {
                return (A) schema;
            }

            return super.getAnnotation(annotationClass);
        }

        @Override
        public int getArgumentCount() {
            return 0;
        }

        @Override
        public String getDeclaredName() {
            return "get" + StringUtils.convertFirstCharToUpperCase(propertyName);
        }

        @Override
        public boolean isGetter() {
            return true;
        }

        @Override
        public ResolvedType getTypeParameterFor(Class<?> erasedSuperType, int parameterIndex) {
            return this.typeContext.getTypeParameterFor(getType(), erasedSuperType, parameterIndex);
        }

        @Override
        public MethodScope withOverriddenType(ResolvedType overriddenType) {
            return new MethodScopeWrapper(this.getMember(), this.getDeclarationDetails(), typeContext, propertyType, propertyName, overriddenType, overrideName);
        }

        @Override
        public MethodScope withOverriddenName(String overriddenName) {
            return new MethodScopeWrapper(this.getMember(), this.getDeclarationDetails(), typeContext, propertyType, propertyName, overrideType, overriddenName);
        }

        @Override
        public ResolvedType getDeclaredType() {
            return propertyType;
        }

        @Override
        public ResolvedType getOverriddenType() {
            return overrideType;
        }

        @Override
        public String getOverriddenName() {
            return overrideName;
        }

        @Override
        public ResolvedType getType() {
            return Optional.ofNullable(overrideType).orElse(propertyType);
        }

        @Override
        public String getName() {
            return propertyName;
        }

        @Override
        protected String doGetSchemaPropertyName() {
            return propertyName;
        }

        private static String resolvePropertyName(ResolvedMethod method) {
            if (method.getRawMember().isAnnotationPresent(SchemaProperty.class)) {
                String overwriteName = method.getRawMember().getAnnotation(SchemaProperty.class).name();
                if (!overwriteName.isEmpty()) {
                    return overwriteName;
                }
            }

            if (method.getName().startsWith("set")) {
                return StringUtils.convertFirstCharToLowerCase(method.getName().substring("set".length()));
            }
            return StringUtils.convertFirstCharToLowerCase(method.getName());
        }
    }
}
