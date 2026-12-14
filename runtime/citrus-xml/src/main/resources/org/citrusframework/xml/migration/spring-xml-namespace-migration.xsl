<?xml version="1.0" encoding="UTF-8"?>
<!--
  ~ Copyright the original author or authors.
  ~
  ~ Licensed under the Apache License, Version 2.0 (the "License");
  ~ you may not use this file except in compliance with the License.
  ~ You may obtain a copy of the License at
  ~
  ~     http://www.apache.org/licenses/LICENSE-2.0
  ~
  ~ Unless required by applicable law or agreed to in writing, software
  ~ distributed under the License is distributed on an "AS IS" BASIS,
  ~ WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  ~ See the License for the specific language governing permissions and
  ~ limitations under the License.
  -->

<!--
  Namespace migration of Spring bean XML test cases (citrus-testcase.xsd in citrus-spring).

  The stylesheet imports the full migration (spring-xml-test-migration.xsl) and reuses its templates for the test case,
  the templates and the test actions. In contrast to the full migration the Spring bean XML envelope (beans, endpoints,
  lifecycle hooks) is kept as is: only the test case and template elements are moved to the namespace of the plain XML DSL
  (citrus-testcase.xsd in citrus-xml). Templates stay in the same file.
-->
<xsl:stylesheet version="1.0"
                xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:spring="http://www.springframework.org/schema/beans"
                xmlns:citrus="http://www.citrusframework.org/schema/testcase"
                xmlns:docker="http://citrusframework.org/schema/docker/testcase"
                xmlns:camel="http://citrusframework.org/schema/camel/testcase"
                xmlns:selenium="http://citrusframework.org/schema/selenium/testcase"
                xmlns:k8s="http://citrusframework.org/schema/kubernetes/testcase"
                xmlns:http="http://citrusframework.org/schema/http/testcase"
                xmlns:ws="http://citrusframework.org/schema/ws/testcase"
                xmlns:jms="http://citrusframework.org/schema/jms/testcase"
                xmlns:si="http://citrusframework.org/schema/spring-integration/testcase"
                xmlns:zookeeper="http://citrusframework.org/schema/zookeeper/testcase"
                xmlns:cucumber="http://www.citrusframework.org/schema/cucumber/testcase"
                xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                xmlns="http://citrusframework.org/schema/xml/testcase"
                exclude-result-prefixes="spring citrus docker camel selenium k8s http ws jms si zookeeper cucumber">

  <xsl:import href="spring-xml-test-migration.xsl"/>

  <!-- Output and whitespace settings are not inherited by xsl:import -->
  <xsl:output method="xml" encoding="UTF-8" indent="yes"
              cdata-section-elements="data builder script source xslt value content"/>

  <xsl:strip-space elements="spring:* citrus:* docker:* camel:* selenium:* k8s:* http:* ws:* jms:* si:* zookeeper:* cucumber:*"/>
  <xsl:preserve-space elements="citrus:data citrus:message citrus:value citrus:script citrus:builder citrus:statement
                                citrus:groovy citrus:xml-data citrus:xslt-data citrus:select citrus:description
                                docker:result camel:language camel:result selenium:script selenium:alert-text
                                k8s:result http:data http:script http:description ws:data jms:description si:description
                                zookeeper:data zookeeper:result zookeeper:description cucumber:description"/>

  <!-- ============================================================== -->
  <!-- Document root                                                  -->
  <!-- ============================================================== -->

  <xsl:template match="/">
    <xsl:copy-of select="comment()"/>
    <xsl:apply-templates select="/spring:beans" mode="spring-root"/>
  </xsl:template>

  <!--
    Rebuilds the Spring bean XML root. The namespace declarations and the schema location of the root are rewritten
    after the transformation (see SpringXmlTestMigration).
  -->
  <xsl:template match="spring:beans" mode="spring-root">
    <xsl:element name="{name()}" namespace="{namespace-uri()}">
      <xsl:for-each select="@*[local-name() != 'schemaLocation' or namespace-uri() != 'http://www.w3.org/2001/XMLSchema-instance']">
        <xsl:copy/>
      </xsl:for-each>
      <xsl:apply-templates select="node()" mode="spring"/>
    </xsl:element>
  </xsl:template>

  <!-- Same output as the full migration but without the schema location (the root keeps its own schema location)
       and without the warning about the separate template files -->
  <xsl:template match="citrus:testcase" mode="root">
    <test name="{@name}">
      <xsl:if test="citrus:meta-info/citrus:author">
        <xsl:attribute name="author"><xsl:value-of select="normalize-space(citrus:meta-info/citrus:author)"/></xsl:attribute>
      </xsl:if>
      <xsl:if test="citrus:meta-info/citrus:status">
        <xsl:attribute name="status"><xsl:value-of select="normalize-space(citrus:meta-info/citrus:status)"/></xsl:attribute>
      </xsl:if>
      <xsl:apply-templates select="citrus:description"/>
      <xsl:apply-templates select="citrus:variables"/>
      <xsl:if test="citrus:actions">
        <actions>
          <xsl:apply-templates select="citrus:actions/*"/>
        </actions>
      </xsl:if>
      <xsl:if test="citrus:finally">
        <finally>
          <xsl:apply-templates select="citrus:finally/*"/>
        </finally>
      </xsl:if>
    </test>
  </xsl:template>

  <xsl:template match="citrus:template" mode="root">
    <template name="{@name}">
      <xsl:attribute name="global-context">
        <xsl:choose>
          <xsl:when test="@global-context"><xsl:value-of select="@global-context"/></xsl:when>
          <xsl:otherwise>true</xsl:otherwise>
        </xsl:choose>
      </xsl:attribute>
      <xsl:apply-templates select="citrus:description"/>
      <actions>
        <xsl:call-template name="nested-actions"/>
      </actions>
    </template>
  </xsl:template>

  <!-- ============================================================== -->
  <!-- Spring bean XML content                                         -->
  <!-- ============================================================== -->

  <xsl:template match="*" mode="spring">
    <xsl:choose>
      <!-- test actions of the modules (http, jms, ...) are converted by the imported templates as well,
           the Spring bean XML configuration namespace (citrus) stays untouched -->
      <!-- the legacy module test case namespaces are canonical www namespaces (e.g. http://www.citrusframework.org/schema/http/testcase),
           while the configuration namespaces (e.g. .../schema/http/config) must stay untouched -->
      <xsl:when test="namespace-uri() = $citrusNs
                    or (starts-with(namespace-uri(), 'http://citrusframework.org/schema/')
                        and namespace-uri() != 'http://citrusframework.org/schema/config'
                        and namespace-uri() != 'http://citrusframework.org/schema/xml/testcase')
                    or (starts-with(namespace-uri(), 'http://www.citrusframework.org/schema/')
                        and substring(namespace-uri(), string-length(namespace-uri()) - 8) = '/testcase'
                        and namespace-uri() != 'http://www.citrusframework.org/schema/config'
                        and namespace-uri() != 'http://www.citrusframework.org/schema/xml/testcase')">
        <xsl:choose>
          <xsl:when test="self::citrus:testcase or self::citrus:template">
            <xsl:apply-templates select="." mode="root"/>
          </xsl:when>
          <xsl:otherwise>
            <xsl:apply-templates select="."/>
          </xsl:otherwise>
        </xsl:choose>
      </xsl:when>
      <xsl:otherwise>
        <xsl:element name="{name()}" namespace="{namespace-uri()}">
          <xsl:for-each select="@*">
            <xsl:copy/>
          </xsl:for-each>
          <xsl:apply-templates select="node()" mode="spring"/>
        </xsl:element>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <xsl:template match="comment()|processing-instruction()" mode="spring">
    <xsl:copy/>
  </xsl:template>

  <!-- Whitespace between child elements is formatting only, the output gets indented anyway -->
  <xsl:template match="text()[normalize-space() = '' and ../*]" mode="spring"/>

  <xsl:template match="text()" mode="spring">
    <xsl:copy/>
  </xsl:template>

</xsl:stylesheet>
