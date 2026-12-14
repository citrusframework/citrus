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

package org.citrusframework.selenium.xml;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.selenium.actions.AbstractSeleniumAction;
import org.citrusframework.selenium.actions.AlertAction;
import org.citrusframework.selenium.actions.CheckInputAction;
import org.citrusframework.selenium.actions.ClearBrowserCacheAction;
import org.citrusframework.selenium.actions.ClickAction;
import org.citrusframework.selenium.actions.CloseWindowAction;
import org.citrusframework.selenium.actions.DropDownSelectAction;
import org.citrusframework.selenium.actions.FindElementAction;
import org.citrusframework.selenium.actions.GetStoredFileAction;
import org.citrusframework.selenium.actions.HoverAction;
import org.citrusframework.selenium.actions.JavaScriptAction;
import org.citrusframework.selenium.actions.MakeScreenshotAction;
import org.citrusframework.selenium.actions.NavigateAction;
import org.citrusframework.selenium.actions.OpenWindowAction;
import org.citrusframework.selenium.actions.PageAction;
import org.citrusframework.selenium.actions.SetInputAction;
import org.citrusframework.selenium.actions.StartBrowserAction;
import org.citrusframework.selenium.actions.StopBrowserAction;
import org.citrusframework.selenium.actions.StoreFileAction;
import org.citrusframework.selenium.actions.SwitchWindowAction;
import org.citrusframework.selenium.actions.WaitUntilAction;
import org.citrusframework.selenium.config.handler.SeleniumConfigNamespaceHandler;
import org.citrusframework.selenium.config.handler.SeleniumTestcaseNamespaceHandler;
import org.citrusframework.selenium.config.xml.AlertActionParser;
import org.citrusframework.selenium.config.xml.CheckInputActionParser;
import org.citrusframework.selenium.config.xml.ClearBrowserCacheActionParser;
import org.citrusframework.selenium.config.xml.ClickActionParser;
import org.citrusframework.selenium.config.xml.CloseWindowActionParser;
import org.citrusframework.selenium.config.xml.DropDownSelectActionParser;
import org.citrusframework.selenium.config.xml.FindElementActionParser;
import org.citrusframework.selenium.config.xml.GetStoredFileActionParser;
import org.citrusframework.selenium.config.xml.HoverActionParser;
import org.citrusframework.selenium.config.xml.JavaScriptActionParser;
import org.citrusframework.selenium.config.xml.MakeScreenshotActionParser;
import org.citrusframework.selenium.config.xml.NavigateActionParser;
import org.citrusframework.selenium.config.xml.OpenWindowActionParser;
import org.citrusframework.selenium.config.xml.PageActionParser;
import org.citrusframework.selenium.config.xml.SeleniumBrowserParser;
import org.citrusframework.selenium.config.xml.SetInputActionParser;
import org.citrusframework.selenium.config.xml.StartBrowserActionParser;
import org.citrusframework.selenium.config.xml.StopBrowserActionParser;
import org.citrusframework.selenium.config.xml.StoreFileActionParser;
import org.citrusframework.selenium.config.xml.SwitchWindowActionParser;
import org.citrusframework.selenium.config.xml.WaitUntilActionParser;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrates a legacy Selenium Spring XML test with the namespace migration tool from #2219 and loads the result
 * with citrus-spring-xml. Execution needs a real browser, so this test verifies the migrated test case loading
 * and the wiring and state of the built actions instead. The fixture covers all elements of the legacy Selenium
 * test case namespace.
 */
class SpringXmlSeleniumNamespaceMigrationTest {

    @Test
    void shouldLoadMigratedTestCaseWithCitrusSpringXml() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/selenium/xml/LegacySeleniumSpring.xml").getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).contains("http://citrusframework.org/schema/xml/testcase");
        assertThat(migrated).doesNotContain("<selenium:");
        assertThat(countOccurrences(migrated, "<selenium")).isEqualTo(23);
        assertThat(countOccurrences(migrated, "browser=\"webBrowser\"")).isEqualTo(23);
        assertThat(countOccurrences(migrated, "<element")).isEqualTo(8);
        assertThat(countOccurrences(migrated, "<option>")).isEqualTo(2);
        assertThat(migrated)
                .contains("Start the Selenium browser")
                .contains("Find heading")
                .contains("<start")
                .contains("<navigate")
                .contains("<find")
                .contains("<click")
                .contains("<hover")
                .contains("<alert ")
                .contains("<page")
                .contains("<set-input")
                .contains("<check-input")
                .contains("<dropdown-select")
                .contains("<wait")
                .contains("<javascript")
                .contains("<screenshot")
                .contains("<open-window")
                .contains("<switch-window")
                .contains("<close-window")
                .contains("<store-file")
                .contains("<get-stored-file")
                .contains("<clear-cache")
                .contains("<stop")
                .contains("page=\"http://localhost:19090\"")
                .contains("until=\"hidden\"")
                .contains("output-dir=\"target\"")
                .contains("accept=\"true\"")
                .contains("accept=\"false\"")
                .contains("name=\"newWindow\"")
                .contains("file-path=\"classpath:download/file.txt\"")
                .contains("file-name=\"file.txt\"")
                .contains("option=\"adult\"")
                .contains("value=\"Citrus\"")
                .contains("checked=\"true\"");

        try (GenericXmlApplicationContext context = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            SeleniumBrowser webBrowser = context.getBean("webBrowser", SeleniumBrowser.class);
            TestCase testCase = context.getBean("LegacySeleniumSpringXmlTest", TestCase.class);
            List<TestAction> actions = testCase.getActions();

            assertThat(actions).hasSize(23);

            StartBrowserAction start = assertAction(actions.get(0), StartBrowserAction.class, "selenium:start", webBrowser);
            assertThat(start.getDescription()).isEqualTo("Start the Selenium browser");

            NavigateAction navigate = assertAction(actions.get(1), NavigateAction.class, "selenium:navigate", webBrowser);
            assertThat(navigate.getPage()).isEqualTo("http://localhost:19090");

            FindElementAction find = assertAction(actions.get(2), FindElementAction.class, "selenium:find", webBrowser);
            assertThat(find.getDescription()).isEqualTo("Find heading");
            assertThat(find.getProperty()).isEqualTo("tag-name");
            assertThat(find.getPropertyValue()).isEqualTo("h1");
            assertThat(find.getTagName()).isEqualTo("h1");
            assertThat(find.getText()).isEqualTo("Welcome!");
            assertThat(find.isDisplayed()).isTrue();
            assertThat(find.isEnabled()).isFalse();
            assertThat(find.getAttributes()).containsEntry("type", "heading");
            assertThat(find.getStyles()).containsEntry("font-size", "40px");

            ClickAction click = assertAction(actions.get(3), ClickAction.class, "selenium:click", webBrowser);
            assertThat(click.getProperty()).isEqualTo("id");
            assertThat(click.getPropertyValue()).isEqualTo("open-alert");

            HoverAction hover = assertAction(actions.get(4), HoverAction.class, "selenium:hover", webBrowser);
            assertThat(hover.getProperty()).isEqualTo("link-text");
            assertThat(hover.getPropertyValue()).isEqualTo("Say Hello!");

            AlertAction acceptAlert = assertAction(actions.get(5), AlertAction.class, "selenium:alert", webBrowser);
            assertThat(acceptAlert.isAccept()).isTrue();
            assertThat(acceptAlert.getText()).isEqualTo("Hello");

            AlertAction dismissAlert = assertAction(actions.get(6), AlertAction.class, "selenium:alert", webBrowser);
            assertThat(dismissAlert.isAccept()).isFalse();
            assertThat(dismissAlert.getText()).isEqualTo("Warning");

            PageAction namedPage = assertAction(actions.get(7), PageAction.class, "selenium:page", webBrowser);
            assertThat(namedPage.getPage()).isSameAs(context.getBean("userForm"));
            assertThat(namedPage.getAction()).isEqualTo("setUserName");
            assertThat(namedPage.getArguments()).containsExactly("${username}");
            assertThat(namedPage.getValidator()).isNull();
            assertThat(namedPage.getType()).isNull();

            PageAction typedPage = assertAction(actions.get(8), PageAction.class, "selenium:page", webBrowser);
            assertThat(typedPage.getPage()).isNull();
            assertThat(typedPage.getType()).isEqualTo("org.citrusframework.selenium.pages.UserFormPage");
            assertThat(typedPage.getAction()).isEqualTo("validate");
            assertThat(typedPage.getValidator()).isSameAs(context.getBean("pageValidator"));
            assertThat(typedPage.getArguments()).isEmpty();

            SetInputAction setInput = assertAction(actions.get(9), SetInputAction.class, "selenium:set-input", webBrowser);
            assertThat(setInput.getValue()).isEqualTo("Citrus");
            assertThat(setInput.getProperty()).isEqualTo("id");
            assertThat(setInput.getPropertyValue()).isEqualTo("username");

            CheckInputAction checkInput = assertAction(actions.get(10), CheckInputAction.class, "selenium:check-input", webBrowser);
            assertThat(checkInput.isChecked()).isTrue();
            assertThat(checkInput.getProperty()).isEqualTo("xpath");
            assertThat(checkInput.getPropertyValue()).isEqualTo("//input[@type='checkbox']");

            DropDownSelectAction dropdownSelect = assertAction(actions.get(11), DropDownSelectAction.class, "selenium:dropdown-select", webBrowser);
            assertThat(dropdownSelect.getOption()).isEqualTo("adult");
            assertThat(dropdownSelect.getOptions()).isEmpty();
            assertThat(dropdownSelect.getProperty()).isEqualTo("id");
            assertThat(dropdownSelect.getPropertyValue()).isEqualTo("age");

            DropDownSelectAction dropdownSelectWithOptions = assertAction(actions.get(12), DropDownSelectAction.class, "selenium:dropdown-select", webBrowser);
            assertThat(dropdownSelectWithOptions.getOption()).isNull();
            assertThat(dropdownSelectWithOptions.getOptions()).containsExactly("Mr.", "Dr.");
            assertThat(dropdownSelectWithOptions.getProperty()).isEqualTo("css-selector");
            assertThat(dropdownSelectWithOptions.getPropertyValue()).isEqualTo("select.title");

            WaitUntilAction wait = assertAction(actions.get(13), WaitUntilAction.class, "selenium:wait", webBrowser);
            assertThat(wait.getCondition()).isEqualTo("hidden");
            assertThat(wait.getProperty()).isEqualTo("name");
            assertThat(wait.getPropertyValue()).isEqualTo("dialog");

            JavaScriptAction javaScript = assertAction(actions.get(14), JavaScriptAction.class, "selenium:javascript", webBrowser);
            assertThat(javaScript.getScript()).isEqualTo("alert('Hello')");
            assertThat(javaScript.getExpectedErrors()).containsExactly("Something went wrong");

            MakeScreenshotAction screenshot = assertAction(actions.get(15), MakeScreenshotAction.class, "selenium:screenshot", webBrowser);
            assertThat(screenshot.getOutputDir()).isEqualTo("target");

            OpenWindowAction openWindow = assertAction(actions.get(16), OpenWindowAction.class, "selenium:open-window", webBrowser);
            assertThat(openWindow.getWindowName()).isEqualTo("newWindow");

            SwitchWindowAction switchWindow = assertAction(actions.get(17), SwitchWindowAction.class, "selenium:switch-window", webBrowser);
            assertThat(switchWindow.getWindowName()).isEqualTo("newWindow");

            CloseWindowAction closeWindow = assertAction(actions.get(18), CloseWindowAction.class, "selenium:close-window", webBrowser);
            assertThat(closeWindow.getWindowName()).isEqualTo("newWindow");

            StoreFileAction storeFile = assertAction(actions.get(19), StoreFileAction.class, "selenium:store-file", webBrowser);
            assertThat(storeFile.getFilePath()).isEqualTo("classpath:download/file.txt");

            GetStoredFileAction getStoredFile = assertAction(actions.get(20), GetStoredFileAction.class, "selenium:get-stored-file", webBrowser);
            assertThat(getStoredFile.getFileName()).isEqualTo("file.txt");

            assertAction(actions.get(21), ClearBrowserCacheAction.class, "selenium:clear-cache", webBrowser);
            assertAction(actions.get(22), StopBrowserAction.class, "selenium:stop", webBrowser);
        }
    }

    @ParameterizedTest
    @ValueSource(classes = {
            SeleniumTestcaseNamespaceHandler.class,
            StartBrowserActionParser.class,
            StopBrowserActionParser.class,
            OpenWindowActionParser.class,
            CloseWindowActionParser.class,
            SwitchWindowActionParser.class,
            ClearBrowserCacheActionParser.class,
            FindElementActionParser.class,
            PageActionParser.class,
            ClickActionParser.class,
            HoverActionParser.class,
            SetInputActionParser.class,
            CheckInputActionParser.class,
            DropDownSelectActionParser.class,
            WaitUntilActionParser.class,
            JavaScriptActionParser.class,
            MakeScreenshotActionParser.class,
            NavigateActionParser.class,
            AlertActionParser.class,
            StoreFileActionParser.class,
            GetStoredFileActionParser.class
    })
    @SuppressWarnings("deprecation")
    void shouldMarkTestCaseNamespaceHandlerAndActionParsersAsDeprecated(Class<?> parserClass) {
        Deprecated deprecated = parserClass.getAnnotation(Deprecated.class);

        assertThat(deprecated).as(parserClass.getName()).isNotNull();
        assertThat(deprecated.since()).isEqualTo("5.3.0");
    }

    @ParameterizedTest
    @ValueSource(classes = {
            SeleniumConfigNamespaceHandler.class,
            SeleniumBrowserParser.class
    })
    void shouldNotMarkConfigNamespaceHandlerAndParserAsDeprecated(Class<?> parserClass) {
        assertThat(parserClass.getAnnotation(Deprecated.class)).as(parserClass.getName()).isNull();
    }

    private static <T extends TestAction> T assertAction(TestAction action, Class<T> actionClass, String name, SeleniumBrowser webBrowser) {
        assertThat(action).isInstanceOf(actionClass);
        assertThat(action.getName()).isEqualTo(name);
        assertThat(((AbstractSeleniumAction) action).getBrowser()).isSameAs(webBrowser);
        return actionClass.cast(action);
    }

    private static int countOccurrences(String text, String substring) {
        return text.split(Pattern.quote(substring), -1).length - 1;
    }
}
