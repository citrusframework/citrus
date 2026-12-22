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

package org.citrusframework.openapi;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import io.swagger.v3.oas.models.media.Schema;
import org.apache.commons.lang3.StringUtils;
import org.citrusframework.base.functions.DefaultFunctionRegistry;
import org.citrusframework.context.TestContext;
import org.citrusframework.openapi.model.OasModelHelper;
import org.citrusframework.openapi.validator.report.ValidationReport.Message;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import org.citrusframework.spi.Resources;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.citrusframework.openapi.OpenApiConstants.FORMAT_DOUBLE;
import static org.citrusframework.openapi.OpenApiConstants.FORMAT_FLOAT;
import static org.citrusframework.openapi.OpenApiConstants.FORMAT_INT32;
import static org.citrusframework.openapi.OpenApiConstants.FORMAT_INT64;
import static org.citrusframework.openapi.OpenApiConstants.FORMAT_UUID;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_ARRAY;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_INTEGER;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_NUMBER;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_STRING;
import static org.citrusframework.openapi.OpenApiTestDataGenerator.createOutboundPayload;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class OpenApiTestDataGeneratorTest {

    private static final TestContext testContext = new TestContext();

    private static OpenApiSpecification openApiSpecification;

    private static SchemaValidator schemaValidator;

    @BeforeAll
    public static void beforeClass() {
        testContext.setFunctionRegistry(new DefaultFunctionRegistry());

        openApiSpecification = OpenApiSpecification.from(
                Resources.fromClasspath("org/citrusframework/openapi/ping/ping-api.yaml"));
        schemaValidator = openApiSpecification.getOpenApiValidationContext()
                .getSchemaValidator();
    }

    static Stream<Arguments> testRandomNumber() {
        return Stream.of(new Object[][]{
                {TYPE_INTEGER, FORMAT_INT32, null, 0, 2, true, true},
                {TYPE_INTEGER, FORMAT_INT32, null, null, null, false, false},
                {TYPE_INTEGER, FORMAT_INT32, null, 0, 100, false, false},
                {TYPE_INTEGER, FORMAT_INT32, null, 0, 2, false, false},
                {TYPE_INTEGER, FORMAT_INT32, null, -100, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT32, null, -2, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT32, null, 0, 100, true, true},
                {TYPE_INTEGER, FORMAT_INT32, null, -100, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT32, null, -2, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT32, null, 0, null, false, false},
                {TYPE_INTEGER, FORMAT_INT32, null, 0, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 11, 0, 12, true, true},
                {TYPE_INTEGER, FORMAT_INT32, 12, null, null, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 13, 0, 100, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 14, 0, 14, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 15, -100, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 16, -16, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 17, 0, 100, true, true},
                {TYPE_INTEGER, FORMAT_INT32, 18, -100, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT32, 19, -20, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT32, 20, 0, null, false, false},
                {TYPE_INTEGER, FORMAT_INT32, 21, 21, 21, false, false},

                {TYPE_INTEGER, FORMAT_INT64, null, 0, 2, true, true},
                {TYPE_INTEGER, FORMAT_INT64, null, null, null, false, false},
                {TYPE_INTEGER, FORMAT_INT64, null, 0, 100, false, false},
                {TYPE_INTEGER, FORMAT_INT64, null, 0, 2, false, false},
                {TYPE_INTEGER, FORMAT_INT64, null, -100, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT64, null, -2, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT64, null, 0, 100, true, true},
                {TYPE_INTEGER, FORMAT_INT64, null, -100, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT64, null, -2, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT64, null, 0, null, false, false},
                {TYPE_INTEGER, FORMAT_INT64, null, 0, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 11, 0, 12, true, true},
                {TYPE_INTEGER, FORMAT_INT64, 12, null, null, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 13, 0, 100, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 14, 0, 14, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 15, -100, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 16, -16, 0, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 17, 0, 100, true, true},
                {TYPE_INTEGER, FORMAT_INT64, 18, -100, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT64, 19, -20, 0, true, true},
                {TYPE_INTEGER, FORMAT_INT64, 20, 0, null, false, false},
                {TYPE_INTEGER, FORMAT_INT64, 21, 21, 21, false, false},

                {TYPE_NUMBER, FORMAT_FLOAT, null, 0, 2, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, null, null, null, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, null, 0, 100, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, null, 0, 2, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, null, -100, 0, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, null, -2, 0, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, null, 0, 100, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, null, -100, 0, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, null, -2, 0, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, null, 0, null, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, null, 0, 0, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 11.123f, 0, 13, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, 12.123f, null, null, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 13.123f, 0, 100, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 14.123f, 0, 14, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 15.123f, -100, 0, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 16.123f, -16, 0, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 17.123f, 0, 100, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, 18.123f, -100, 0, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, 19.123f, -21, 0, true, true},
                {TYPE_NUMBER, FORMAT_FLOAT, 20.123f, 0, null, false, false},
                {TYPE_NUMBER, FORMAT_FLOAT, 21.123f, 21.122f, 21.124f, false, false},

                {TYPE_NUMBER, FORMAT_DOUBLE, null, 0, 2, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, null, null, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, 0, 100, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, 0, 2, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, -100, 0, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, -2, 0, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, 0, 100, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, -100, 0, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, -2, 0, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, 0, null, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, null, 0, 0, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 11.123d, 0, 13, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, 12.123d, null, null, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 13.123d, 0, 100, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 14.123d, 0, 14, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 15.123d, -100, 0, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 16.123d, -16, 0, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 17.123d, 0, 100, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, 18.123d, -100, 0, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, 19.123d, -21, 0, true, true},
                {TYPE_NUMBER, FORMAT_DOUBLE, 20.123d, 0, null, false, false},
                {TYPE_NUMBER, FORMAT_DOUBLE, 21.123d, 21.122d, 21.124d, false, false},
        }).map(Arguments::of);
    }

    static Stream<Arguments> testPingApiSchemas() {
        return Stream.of(new Object[][]{
                // Composites currently do not work properly - validation fails
                //{"AnyOfType"},
                //{"AllOfType"},
                //{"PingRespType"},
                {"OneOfType"},
                {"StringsType"},
                {"DatesType"},
                {"NumbersType"},
                {"PingReqType"},
                {"Detail1"},
                {"Detail2"},
                {"BooleanType"},
                {"EnumType"},
                {"NestedType"},
                {"MultipleOfType"},
                {"SimpleArrayType"},
                {"ComplexArrayType"},
                {"ArrayOfArraysType"},
                {"NullableType"},
                {"DefaultValueType"},
        }).map(Arguments::of);
    }

    @Test
    public void testUuidFormat() {
        OpenApi30Schema stringSchema = new OpenApi30SchemaImpl();
        stringSchema.setType(TYPE_STRING);
        stringSchema.setFormat(FORMAT_UUID);

        String uuidRandomValue = OpenApiTestDataGenerator.createRandomValueExpression(stringSchema);
        String finalUuidRandomValue = testContext.replaceDynamicContentInString(uuidRandomValue);
        Pattern uuidPattern = Pattern.compile(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

        assertTrue(uuidPattern.matcher(finalUuidRandomValue).matches());
    }

    @ParameterizedTest(name = "type={0}, format={1}, multipleOf={2}")
    @MethodSource("testRandomNumber")
    public void testRandomNumber(String type,
                          String format,
                          Number multipleOf,
                          Number minimum,
                          Number maximum,
                          boolean exclusiveMinimum,
                          boolean exclusiveMaximum) {
        OpenApi30Schema testSchema = new OpenApi30SchemaImpl();
        testSchema.setType(type);
        testSchema.setFormat(format);
        testSchema.setMultipleOf(multipleOf);
        testSchema.setMinimum(minimum);
        testSchema.setMaximum(maximum);
        testSchema.setExclusiveMinimum(exclusiveMinimum);
        testSchema.setExclusiveMaximum(exclusiveMaximum);

        for (int i = 0; i < 1000; i++) {
            String randomValue = createOutboundPayload(
                    testSchema, openApiSpecification);
            String finalRandomValue = testContext.resolveDynamicValue(randomValue);
            BigDecimal value = new BigDecimal(finalRandomValue);

            if (multipleOf != null) {
                BigDecimal remainder = value.remainder(new BigDecimal(multipleOf.toString()));

                assertEquals(
                        0, remainder.compareTo(BigDecimal.ZERO),
                        "Expected %s to be a multiple of %s! Remainder is %s".formatted(
                                finalRandomValue, multipleOf,
                                remainder));
            }

            if (maximum != null) {
                if (exclusiveMaximum) {
                    assertTrue(value.doubleValue() < testSchema.getMaximum().doubleValue(),
                            "Expected %s to be lower than %s!".formatted(
                                    finalRandomValue, maximum));
                } else {
                    assertTrue(value.doubleValue() <= testSchema.getMaximum().doubleValue(),
                            "Expected %s to be lower or equal than %s!".formatted(
                                    finalRandomValue, maximum));
                }
            }

            if (minimum != null) {
                if (exclusiveMinimum) {
                    assertTrue(value.doubleValue() > testSchema.getMinimum().doubleValue(),
                            "Expected %s to be larger than %s!".formatted(
                                    finalRandomValue, minimum));
                } else {
                    assertTrue(value.doubleValue() >= testSchema.getMinimum().doubleValue(),
                            "Expected %s to be larger or equal than %s!".formatted(
                                    finalRandomValue, minimum));
                }
            }
        }
    }

    @Test
    public void testPattern() {
        OpenApi30Schema stringSchema = new OpenApi30SchemaImpl();
        stringSchema.setType(TYPE_STRING);

        String exp = "[0-3]([a-c]|[e-g]{1,2})";
        stringSchema.setPattern(exp);

        String randomValue = OpenApiTestDataGenerator.createRandomValueExpression(stringSchema);
        String finalRandomValue = testContext.replaceDynamicContentInString(randomValue);
        assertTrue(finalRandomValue.matches(exp), "Value '%s' does not match expression '%s'".formatted(finalRandomValue, exp));
    }

    @ParameterizedTest(name = "schemaType={0}")
    @MethodSource("testPingApiSchemas")
    public void testPingApiSchemas(String schemaType) throws IOException {
        io.apitomy.datamodels.models.Schema schema = OasModelHelper.getSchemaDefinitions(
                openApiSpecification.getOpenApiDoc(null)).get(schemaType);

        Schema<?> swaggerValidationSchema = openApiSpecification.getOpenApiValidationContext()
                .getSwaggerOpenApi().getComponents().getSchemas().get(schemaType);

        assertNotNull(schema);

        for (int i = 0; i < 100; i++) {
            String randomValue = createOutboundPayload(schema, openApiSpecification);
            assertNotNull(randomValue);

            String finalJsonAsText = testContext.replaceDynamicContentInString(randomValue);

            JsonNode valueNode = new JsonMapper().readTree(
                    testContext.replaceDynamicContentInString(finalJsonAsText));
            ValidationReport validationReport = schemaValidator.validate(() -> valueNode,
                    swaggerValidationSchema, null);

            String message = """
                    Json is invalid according to schema.
                    Message: %s
                    Report: %s
                    """.formatted(finalJsonAsText, validationReport.getMessages().stream().map(
                    Message::getMessage).collect(Collectors.joining("\n")));
            assertFalse(validationReport.hasErrors(), message);
        }
    }

    @Test
    public void testArray() {
        OpenApi30Schema arraySchema = new OpenApi30SchemaImpl();
        arraySchema.setType(TYPE_ARRAY);

        OpenApi30Schema stringSchema = new OpenApi30SchemaImpl();
        stringSchema.setType(TYPE_STRING);
        stringSchema.setMinLength(5);
        stringSchema.setMaxLength(15);

        arraySchema.setItems(stringSchema);

        for (int i = 0; i < 10; i++) {
            String randomValue = createOutboundPayload(arraySchema, openApiSpecification);
            int nElements = StringUtils.countMatches(randomValue, "citrus:randomString");
            assertTrue(nElements > 0);
        }
    }

    @Test
    public void testArrayMinItems() {
        OpenApi30Schema arraySchema = new OpenApi30SchemaImpl();
        arraySchema.setType(TYPE_ARRAY);
        arraySchema.setMinItems(5);

        OpenApi30Schema stringSchema = new OpenApi30SchemaImpl();
        stringSchema.setType(TYPE_STRING);
        stringSchema.setMinLength(5);
        stringSchema.setMaxLength(15);

        arraySchema.setItems(stringSchema);

        for (int i = 0; i < 10; i++) {
            String randomValue = createOutboundPayload(arraySchema, openApiSpecification);
            int nElements = StringUtils.countMatches(randomValue, "citrus:randomString(15)");
            assertTrue(nElements <= 5);
        }
    }

    @Test
    public void testArrayMaxItems() {
        OpenApi30Schema arraySchema = new OpenApi30SchemaImpl();
        arraySchema.setType(TYPE_ARRAY);
        arraySchema.setMinItems(2);
        arraySchema.setMaxItems(5);

        OpenApi30Schema stringSchema = new OpenApi30SchemaImpl();
        stringSchema.setType(TYPE_STRING);
        stringSchema.setMinLength(10);
        stringSchema.setMaxLength(15);

        arraySchema.setItems(stringSchema);

        Pattern pattern = Pattern.compile("citrus:randomString\\(1[0-5],MIXED,true,10\\)");
        for (int i = 0; i < 100; i++) {
            String randomArrayValue = createOutboundPayload(arraySchema, openApiSpecification);

            Matcher matcher = pattern.matcher(randomArrayValue);
            int matches = 0;
            while (matcher.find()) {
                matches++;
            }

            assertTrue(2 <= matches && matches <= 5,
                    "Expected random array string with number of elements between 2 and 4 but found %s: %s".formatted(
                            matches, randomArrayValue));
        }
    }
}
