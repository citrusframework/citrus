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

package org.citrusframework.jbang.cli.transform;

import org.junit.jupiter.api.Assertions;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;

public class DslConverterTest {

    @Test
    public void shouldRoundTripXmlTestThroughYaml() {
        String xml = """
                <test xmlns="http://citrusframework.org/schema/xml/testcase" name="ComplexTest" author="Citrus" status="FINAL">
                  <description>Complex test</description>
                  <variables>
                    <variable name="greeting" value="Hello"/>
                  </variables>
                  <endpoints>
                    <endpoint type="direct" name="orders">
                      <properties>
                        <property name="queueName" value="orders"/>
                      </properties>
                    </endpoint>
                  </endpoints>
                  <actions>
                    <create-variables>
                      <variable name="generated" value="yes"/>
                    </create-variables>
                    <send endpoint="orders">
                      <message>
                        <headers ignore-case="true">
                          <header name="operation" value="createOrUpdate"/>
                          <header name="nested">
                            <fragment><Header xmlns="http://citrusframework.org/test"><operation>hello</operation></Header></fragment>
                          </header>
                        </headers>
                        <body>
                          <payload><Order xmlns="http://citrusframework.org/test"><id>1001</id></Order></payload>
                        </body>
                      </message>
                      <extract>
                        <header name="operation" variable="op"/>
                      </extract>
                    </send>
                    <receive endpoint="orders">
                      <message>
                        <body><data><![CDATA[{"status":"ok"}]]></data></body>
                      </message>
                      <selector>
                        <element name="operation" value="createOrUpdate"/>
                      </selector>
                    </receive>
                    <echo message="Done"/>
                  </actions>
                  <finally>
                    <echo message="Finally"/>
                  </finally>
                </test>
                """;

        String yaml = DslConverter.xmlToYaml(xml);
        Assertions.assertTrue(yaml.contains("headerIgnoreCase: true"));
        Assertions.assertTrue(yaml.contains("extract:"));
        Assertions.assertTrue(yaml.contains("selector:"));
        Assertions.assertTrue(yaml.contains("finally:"));

        String convertedXml = DslConverter.yamlToXml(yaml);
        Assertions.assertTrue(convertedXml.contains("<fragment>"));
        Assertions.assertTrue(convertedXml.contains("<extract>"));
        Assertions.assertTrue(convertedXml.contains("ignore-case=\"true\""));

        String roundTrippedYaml = DslConverter.xmlToYaml(convertedXml);
        Assertions.assertEquals(yaml, roundTrippedYaml);
    }

    @Test
    public void shouldRoundTripMultiTestSuiteThroughYaml() {
        String xml = """
                <test-suite xmlns="http://citrusframework.org/schema/xml/testcase" name="mixed">
                  <description>Mixed suite</description>
                  <before-all>
                    <echo message="Before all"/>
                  </before-all>
                  <after-all>
                    <echo message="After all"/>
                  </after-all>
                  <tests>
                    <test name="first" author="Citrus" status="FINAL">
                      <actions>
                        <echo message="First"/>
                      </actions>
                    </test>
                    <test name="second">
                      <actions>
                        <sleep milliseconds="50"/>
                      </actions>
                    </test>
                  </tests>
                </test-suite>
                """;

        String yaml = DslConverter.xmlToYaml(xml);
        Assertions.assertTrue(yaml.startsWith("test-suite:"));
        Assertions.assertTrue(yaml.contains("beforeAll:"));
        Assertions.assertTrue(yaml.contains("tests:"));

        String convertedXml = DslConverter.yamlToXml(yaml);
        String roundTrippedYaml = DslConverter.xmlToYaml(convertedXml);
        Assertions.assertEquals(yaml, roundTrippedYaml);
    }

    @Test
    public void shouldConvertLegacyActionReferenceKey() {
        String yaml = """
                name: RefTest
                actions:
                  - action:
                      ref: echoAction
                """;

        String xml = DslConverter.yamlToXml(yaml);
        Assertions.assertTrue(xml.contains("<action reference=\"echoAction\"/>"));
    }

    @Test
    public void shouldRoundTripTemplateThroughYaml() {
        String xml = """
                <template xmlns="http://citrusframework.org/schema/xml/testcase" name="myTemplate">
                  <description>Sample template</description>
                  <parameters>
                    <parameter name="message"/>
                  </parameters>
                  <actions>
                    <echo message="${message}"/>
                  </actions>
                </template>
                """;

        String yaml = DslConverter.xmlToYaml(xml);
        String convertedXml = DslConverter.yamlToXml(yaml, true);
        Assertions.assertTrue(convertedXml.contains("<template"));
        Assertions.assertEquals(yaml, DslConverter.xmlToYaml(convertedXml));
    }

    @Test
    public void shouldPreserveRawYamlScalarText() {
        String yaml = """
                name: RawScalars
                variables:
                  - name: code
                    value: 007
                  - name: flag
                    value: on
                  - name: date
                    value: 2024-01-02
                actions:
                  - echo:
                      message: ok
                """;

        String xml = DslConverter.yamlToXml(yaml);
        Assertions.assertTrue(xml.contains("value=\"007\""), xml);
        Assertions.assertTrue(xml.contains("value=\"on\""), xml);
        Assertions.assertTrue(xml.contains("value=\"2024-01-02\""), xml);
    }

    @Test
    public void shouldRejectUnknownYamlKeys() {
        String yaml = """
                name: UnknownKey
                actions:
                  - echo:
                      message: hi
                      unsupportedField: x
                """;

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> DslConverter.yamlToXml(yaml));
        Assertions.assertTrue(error.getMessage().contains("unsupportedField"), error.getMessage());
    }

    @Test
    public void shouldRejectUnsupportedCustomEndpoints() {
        String yaml = """
                name: CustomEndpoint
                endpoints:
                  - name: custom
                    customEndpoint:
                      target: somewhere
                actions:
                  - echo:
                      message: hi
                """;

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> DslConverter.yamlToXml(yaml));
        Assertions.assertTrue(error.getMessage().contains("custom endpoint"), error.getMessage());
    }

    @Test
    public void shouldDetectSourceKindsFromContent() {
        Assertions.assertTrue(DslConverter.isTestSource("<test name=\"x\"/>", "xml"));
        Assertions.assertFalse(DslConverter.isTestSource("<project/>", "xml"));
        Assertions.assertTrue(DslConverter.isTemplateSource("<template name=\"t\"/>", "xml"));
        Assertions.assertTrue(DslConverter.isTestSource("name: x\nactions: []\n", "yaml"));
        Assertions.assertFalse(DslConverter.isTestSource("server:\n  port: 8080\n", "yaml"));
        Assertions.assertFalse(DslConverter.isTestSource("name: my-app\ndescription: Helm chart\nauthor: team\nstatus: active\n", "yaml"));
        Assertions.assertTrue(DslConverter.isTemplateSource("globalContext: false\nname: t\n", "yaml"));
    }
}
