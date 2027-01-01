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

package org.citrusframework.selenium.endpoint;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.mockito.Mockito;
import org.openqa.selenium.MutableCapabilities;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.firefox.FirefoxProfile;
import org.openqa.selenium.ie.InternetExplorerDriver;
import org.openqa.selenium.ie.InternetExplorerOptions;
import org.openqa.selenium.remote.CapabilityType;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.safari.SafariDriver;
import org.openqa.selenium.safari.SafariOptions;


@Isolated("Mutates the shared Log4j LoggerContext configuration")
public class SeleniumBrowserOptionsTest {

    @Test
    public void shouldCreateChromeOptionsWithDefaults() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("chrome")
                .build();

        ChromeOptions options = browser.chromeOptions();

        Assertions.assertTrue(chromeArgs(options).isEmpty());
    }

    @Test
    public void shouldCreateChromeOptionsWithHeadlessAndArguments() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("chrome")
                .headless(true)
                .argument("--disable-gpu")
                .argument("--no-sandbox")
                .build();

        ChromeOptions options = browser.chromeOptions();

        Assertions.assertEquals(chromeArgs(options), List.of("--headless=new", "--disable-gpu", "--no-sandbox"));
    }

    @Test
    public void shouldCreateEdgeOptionsWithHeadlessAndArguments() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("edge")
                .headless(true)
                .argument("--disable-gpu")
                .build();

        EdgeOptions options = browser.edgeOptions();

        Assertions.assertEquals(edgeArgs(options), List.of("--headless=new", "--disable-gpu"));
    }

    @Test
    public void shouldCreateFirefoxOptionsWithHeadlessAndArguments() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("firefox")
                .headless(true)
                .argument("--width=1280")
                .build();

        FirefoxOptions options = browser.firefoxOptions();

        Assertions.assertEquals(firefoxArgs(options), List.of("-headless", "--width=1280"));
        Assertions.assertNotNull(options.getProfile());
    }

    @Test
    public void shouldWarnOnUnsupportedBrowserOptionsForSafari() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("safari")
                .headless(true)
                .argument("--disable-gpu")
                .build();

        LoggerContext loggerContext = LoggerContext.getContext(false);
        Configuration configuration = loggerContext.getConfiguration();
        LoggerConfig loggerConfig = new LoggerConfig(SeleniumBrowser.class.getName(), Level.WARN, true);
        CapturingAppender appender = new CapturingAppender();
        appender.start();
        loggerConfig.addAppender(appender, Level.WARN, null);
        configuration.addLogger(SeleniumBrowser.class.getName(), loggerConfig);
        loggerContext.updateLoggers();

        try {
            browser.warnOnUnsupportedBrowserOptions("safari");

            List<String> warnings = appender.events.stream()
                    .filter(event -> event.getLevel() == Level.WARN)
                    .map(event -> event.getMessage().getFormattedMessage())
                    .filter(message -> message.contains("safari"))
                    .toList();
            Assertions.assertEquals(warnings.size(), 1);
        } finally {
            configuration.removeLogger(SeleniumBrowser.class.getName());
            loggerContext.updateLoggers();
            appender.stop();
        }
    }

    @Test
    public void shouldNotWarnOnDefaultBrowserOptionsForSafari() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("safari")
                .build();

        LoggerContext loggerContext = LoggerContext.getContext(false);
        Configuration configuration = loggerContext.getConfiguration();
        LoggerConfig loggerConfig = new LoggerConfig(SeleniumBrowser.class.getName(), Level.WARN, true);
        CapturingAppender appender = new CapturingAppender();
        appender.start();
        loggerConfig.addAppender(appender, Level.WARN, null);
        configuration.addLogger(SeleniumBrowser.class.getName(), loggerConfig);
        loggerContext.updateLoggers();

        try {
            browser.warnOnUnsupportedBrowserOptions("safari");

            List<LogEvent> warnings = appender.events.stream()
                    .filter(event -> event.getLevel() == Level.WARN)
                    .toList();
            Assertions.assertTrue(warnings.isEmpty());
        } finally {
            configuration.removeLogger(SeleniumBrowser.class.getName());
            loggerContext.updateLoggers();
            appender.stop();
        }
    }

    @Test
    public void shouldApplyTemporaryDownloadDefaultsToLocalChrome() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder().type("chrome").build();
        List<List<?>> constructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(ChromeDriver.class,
                (mock, context) -> constructorArgs.add(context.arguments()))) {
            try {
                browser.start();
                ChromeOptions options = (ChromeOptions) constructorArgs.get(0).get(0);
                Map<String, Object> prefs = chromiumPrefs(options, ChromeOptions.CAPABILITY);

                Assertions.assertFalse((Boolean) prefs.get("download.prompt_for_download"));
                Path directory = Path.of((String) prefs.get("download.default_directory"));
                Assertions.assertTrue(Files.isDirectory(directory));
            } finally {
                browser.stop();
            }
        }
    }

    @Test
    public void shouldApplyTemporaryDownloadDefaultsToLocalEdge() {
        SeleniumBrowser browser = new SeleniumBrowserBuilder().type("edge").build();
        List<List<?>> constructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(EdgeDriver.class,
                (mock, context) -> constructorArgs.add(context.arguments()))) {
            try {
                browser.start();
                EdgeOptions options = (EdgeOptions) constructorArgs.get(0).get(0);
                Map<String, Object> prefs = chromiumPrefs(options, EdgeOptions.CAPABILITY);

                Assertions.assertFalse((Boolean) prefs.get("download.prompt_for_download"));
                Path directory = Path.of((String) prefs.get("download.default_directory"));
                Assertions.assertTrue(Files.isDirectory(directory));
            } finally {
                browser.stop();
            }
        }
    }

    @Test
    public void shouldNotApplyLocalDownloadDefaultsToRemoteChromeOrEdge() {
        Map<String, Object> chromePrefs = chromiumPrefs(remoteOptions("chrome"), ChromeOptions.CAPABILITY);
        Map<String, Object> edgePrefs = chromiumPrefs(remoteOptions("edge"), EdgeOptions.CAPABILITY);

        Assertions.assertFalse(chromePrefs.containsKey("download.default_directory"));
        Assertions.assertFalse(chromePrefs.containsKey("download.prompt_for_download"));
        Assertions.assertFalse(edgePrefs.containsKey("download.default_directory"));
        Assertions.assertFalse(edgePrefs.containsKey("download.prompt_for_download"));
    }

    @Test
    public void shouldMergeConfiguredChromeOptionsWithoutMutatingConfiguredBean() {
        ChromeOptions configured = new ChromeOptions();
        configured.addArguments("--user-arg");
        configured.setExperimentalOption("prefs", Map.of("profile.default_content_setting_values.notifications", 2));

        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("chrome")
                .options(configured)
                .headless(true)
                .argument("--citrus-arg")
                .build();

        ChromeOptions effective = browser.chromeOptions();

        Assertions.assertTrue(chromeArgs(effective).containsAll(List.of("--user-arg", "--headless=new", "--citrus-arg")));
        Assertions.assertFalse(chromeArgs(configured).contains("--headless=new"));
        Assertions.assertFalse(chromeArgs(configured).contains("--citrus-arg"));
        Assertions.assertTrue(chromiumPrefs(effective, ChromeOptions.CAPABILITY).containsKey("profile.default_content_setting_values.notifications"));
        Assertions.assertFalse(chromiumPrefs(configured, ChromeOptions.CAPABILITY).containsKey("download.default_directory"));
    }

    @Test
    public void shouldPreserveConfiguredChromiumDownloadPreferences() {
        ChromeOptions configured = new ChromeOptions();
        configured.setExperimentalOption("prefs", Map.of(
                "download.default_directory", "/custom/downloads",
                "download.prompt_for_download", true,
                "custom.setting", "kept"));
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("chrome")
                .options(configured)
                .build();

        List<List<?>> constructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(ChromeDriver.class,
                (mock, context) -> constructorArgs.add(context.arguments()))) {
            try {
                browser.start();
                ChromeOptions effective = (ChromeOptions) constructorArgs.get(0).get(0);
                Map<String, Object> prefs = chromiumPrefs(effective, ChromeOptions.CAPABILITY);

                Assertions.assertEquals("/custom/downloads", prefs.get("download.default_directory"));
                Assertions.assertEquals(true, prefs.get("download.prompt_for_download"));
                Assertions.assertEquals("kept", prefs.get("custom.setting"));
            } finally {
                browser.stop();
            }
        }
    }

    @Test
    public void shouldPreserveConfiguredEdgeDownloadPreference() {
        EdgeOptions configured = new EdgeOptions();
        configured.setExperimentalOption("prefs", Map.of("download.prompt_for_download", true));
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("edge")
                .options(configured)
                .build();
        List<List<?>> constructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(EdgeDriver.class,
                (mock, context) -> constructorArgs.add(context.arguments()))) {
            try {
                browser.start();
                EdgeOptions effective = (EdgeOptions) constructorArgs.get(0).get(0);
                Map<String, Object> prefs = chromiumPrefs(effective, EdgeOptions.CAPABILITY);

                Assertions.assertEquals(true, prefs.get("download.prompt_for_download"));
                Assertions.assertTrue(Files.isDirectory(Path.of((String) prefs.get("download.default_directory"))));
            } finally {
                browser.stop();
            }
        }
    }

    @Test
    public void shouldPreserveConfiguredFirefoxOptionsProfileAndApplyLocalDownloadDirectory() {
        FirefoxProfile configuredProfile = new FirefoxProfile();
        configuredProfile.setPreference("custom.preference", "configured");
        FirefoxOptions configured = new FirefoxOptions().setProfile(configuredProfile);
        SeleniumBrowser browser = new SeleniumBrowserBuilder().type("firefox").options(configured).build();
        List<List<?>> constructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(FirefoxDriver.class,
                (mock, context) -> constructorArgs.add(context.arguments()))) {
            try {
                browser.start();
                FirefoxOptions effective = (FirefoxOptions) constructorArgs.get(0).get(0);
                FirefoxProfile profile = effective.getProfile();
                Assertions.assertNotNull(profile);
                Assertions.assertEquals("configured", profile.getStringPreference("custom.preference", null));
                Assertions.assertEquals(-1, profile.getIntegerPreference("browser.download.folderList", -1));
                Path directory = Path.of(profile.getStringPreference("browser.download.dir", null));
                Assertions.assertTrue(Files.isDirectory(directory));
            } finally {
                browser.stop();
            }
        }
    }

    @Test
    public void shouldDefaultAcceptInsecureCertsForFirefox() {
        FirefoxOptions options = new SeleniumBrowserBuilder()
                .type("firefox")
                .build()
                .firefoxOptions();

        Assertions.assertEquals(true, options.asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
    }

    @Test
    public void shouldPreserveExplicitAcceptInsecureCertsFalseForFirefox() {
        FirefoxOptions configured = new FirefoxOptions();
        configured.setAcceptInsecureCerts(false);

        FirefoxOptions options = new SeleniumBrowserBuilder()
                .type("firefox")
                .options(configured)
                .build()
                .firefoxOptions();

        Assertions.assertEquals(false, options.asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
    }

    @Test
    public void shouldNotForceAcceptInsecureCertsForLocalChromeOrEdge() {
        Assertions.assertFalse(new SeleniumBrowserBuilder().type("chrome").build()
                .chromeOptions().asMap().containsKey(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertFalse(new SeleniumBrowserBuilder().type("edge").build()
                .edgeOptions().asMap().containsKey(CapabilityType.ACCEPT_INSECURE_CERTS));
    }

    @Test
    public void shouldApplyAcceptInsecureCertsDefaultsToRemoteBrowsers() {
        Assertions.assertEquals(true, remoteOptions("firefox").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertEquals(true, remoteOptions("chrome").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertEquals(true, remoteOptions("MicrosoftEdge").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertEquals(true, remoteOptions("internet explorer").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertFalse(remoteOptions("safari").asMap().containsKey(CapabilityType.ACCEPT_INSECURE_CERTS));
    }

    @Test
    public void shouldPreserveExplicitAcceptInsecureCertsFalseForRemoteBrowsers() {
        ChromeOptions chrome = new ChromeOptions();
        chrome.setAcceptInsecureCerts(false);
        EdgeOptions edge = new EdgeOptions();
        edge.setAcceptInsecureCerts(false);
        FirefoxOptions firefox = new FirefoxOptions();
        firefox.setAcceptInsecureCerts(false);
        InternetExplorerOptions ie = new InternetExplorerOptions();
        ie.setCapability(CapabilityType.ACCEPT_INSECURE_CERTS, false);

        Assertions.assertEquals(false, new SeleniumBrowserBuilder().options(chrome).build()
                .remoteOptions("chrome").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertEquals(false, new SeleniumBrowserBuilder().options(edge).build()
                .remoteOptions("MicrosoftEdge").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertEquals(false, new SeleniumBrowserBuilder().options(firefox).build()
                .remoteOptions("firefox").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
        Assertions.assertEquals(false, new SeleniumBrowserBuilder().options(ie).build()
                .remoteOptions("internet explorer").asMap().get(CapabilityType.ACCEPT_INSECURE_CERTS));
    }

    @Test
    public void shouldRejectInvalidBrowserOptionsTypes() {
        var plain = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> browserWith("chrome", new MutableCapabilities()).validateBrowserOptions("chrome"));
        Assertions.assertEquals("Invalid browser options type 'org.openqa.selenium.MutableCapabilities' for browser type 'chrome' - expected 'ChromeOptions'", plain.getMessage());

        var mismatch = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> browserWith("firefox", new ChromeOptions()).validateBrowserOptions("firefox"));
        Assertions.assertEquals("Invalid browser options type 'org.openqa.selenium.chrome.ChromeOptions' for browser type 'firefox' - expected 'FirefoxOptions'", mismatch.getMessage());

        var htmlUnit = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> browserWith("htmlunit", new ChromeOptions()).validateBrowserOptions("htmlunit"));
        Assertions.assertEquals("Browser options are not supported for browser type 'htmlunit'", htmlUnit.getMessage());

        var safari = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> browserWith("safari", new ChromeOptions()).validateBrowserOptions("safari"));
        Assertions.assertEquals("Invalid browser options type 'org.openqa.selenium.chrome.ChromeOptions' for browser type 'safari' - expected 'SafariOptions'", safari.getMessage());
    }

    @Test
    public void shouldAcceptTypedBrowserOptionsAndSubclasses() {
        Assertions.assertDoesNotThrow(() -> browserWith("chrome", new ChromeOptions() {}).validateBrowserOptions("chrome"));
        Assertions.assertDoesNotThrow(() -> browserWith("googlechrome", new ChromeOptions()).validateBrowserOptions("googlechrome"));
        Assertions.assertDoesNotThrow(() -> browserWith("MicrosoftEdge", new EdgeOptions()).validateBrowserOptions("MicrosoftEdge"));
        Assertions.assertDoesNotThrow(() -> browserWith("firefox", new FirefoxOptions()).validateBrowserOptions("firefox"));
        Assertions.assertDoesNotThrow(() -> browserWith("safari", new SafariOptions()).validateBrowserOptions("safari"));
        Assertions.assertDoesNotThrow(() -> browserWith("internet explorer", new InternetExplorerOptions()).validateBrowserOptions("internet explorer"));
    }

    @Test
    public void shouldPassConfiguredOptionsToLocalSafariAndInternetExplorerDrivers() {
        SafariOptions safari = new SafariOptions();
        safari.setAutomaticInspection(true);
        SeleniumBrowser safariBrowser = new SeleniumBrowserBuilder().type("safari").options(safari).build();
        List<List<?>> safariConstructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(SafariDriver.class,
                (mock, context) -> safariConstructorArgs.add(context.arguments()))) {
            try {
                safariBrowser.start();
                Assertions.assertEquals(1, mocked.constructed().size());
                Assertions.assertEquals(1, safariConstructorArgs.get(0).size());
                SafariOptions passed = (SafariOptions) safariConstructorArgs.get(0).get(0);
                Assertions.assertEquals(true, passed.getAutomaticInspection());
            } finally {
                safariBrowser.stop();
            }
        }

        InternetExplorerOptions ie = new InternetExplorerOptions();
        ie.setCapability("custom:ie", "configured");
        SeleniumBrowser ieBrowser = new SeleniumBrowserBuilder().type("internet explorer").options(ie).build();
        List<List<?>> ieConstructorArgs = new ArrayList<>();
        try (var mocked = Mockito.mockConstruction(InternetExplorerDriver.class,
                (mock, context) -> ieConstructorArgs.add(context.arguments()))) {
            try {
                ieBrowser.start();
                Assertions.assertEquals(1, mocked.constructed().size());
                Assertions.assertEquals(1, ieConstructorArgs.get(0).size());
                InternetExplorerOptions passed = (InternetExplorerOptions) ieConstructorArgs.get(0).get(0);
                Assertions.assertEquals("configured", passed.getCapability("custom:ie"));
            } finally {
                ieBrowser.stop();
            }
        }
    }

    @Test
    public void shouldCreateRemoteSafariDriverAndRejectRemoteHtmlUnit() {
        List<List<?>> remoteConstructorArgs = new ArrayList<>();
        SeleniumBrowser safariBrowser = new SeleniumBrowserBuilder()
                .type("safari")
                .options(new SafariOptions())
                .remoteServer("http://localhost:4444/wd/hub")
                .build();
        try (var mocked = Mockito.mockConstruction(RemoteWebDriver.class,
                (mock, context) -> remoteConstructorArgs.add(context.arguments()))) {
            try {
                safariBrowser.start();
                Assertions.assertEquals(1, mocked.constructed().size());
                Assertions.assertEquals(2, remoteConstructorArgs.get(0).size());
                Assertions.assertInstanceOf(SafariOptions.class, remoteConstructorArgs.get(0).get(1));
            } finally {
                safariBrowser.stop();
            }
        }

        SeleniumBrowser htmlUnitBrowser = new SeleniumBrowserBuilder()
                .type("htmlunit")
                .remoteServer("http://localhost:4444/wd/hub")
                .build();
        var e = Assertions.assertThrows(CitrusRuntimeException.class, htmlUnitBrowser::start);
        Assertions.assertEquals("Unsupported remote browser type: htmlunit", e.getMessage());
    }

    @Test
    public void customWebDriverShouldIgnoreOptionsWithWarning() {
        WebDriver customDriver = Mockito.mock(WebDriver.class);
        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .type("chrome")
                .options(new MutableCapabilities())
                .webDriver(customDriver)
                .build();
        LoggerContext loggerContext = LoggerContext.getContext(false);
        Configuration configuration = loggerContext.getConfiguration();
        LoggerConfig loggerConfig = new LoggerConfig(SeleniumBrowser.class.getName(), Level.WARN, true);
        CapturingAppender appender = new CapturingAppender();
        appender.start();
        loggerConfig.addAppender(appender, Level.WARN, null);
        configuration.addLogger(SeleniumBrowser.class.getName(), loggerConfig);
        loggerContext.updateLoggers();
        try {
            browser.start();
            Assertions.assertSame(customDriver, browser.getWebDriver());
            Assertions.assertTrue(appender.events.stream()
                    .map(event -> event.getMessage().getFormattedMessage())
                    .anyMatch(message -> message.contains("options") && message.contains("ignored")));
        } finally {
            browser.stop();
            configuration.removeLogger(SeleniumBrowser.class.getName());
            loggerContext.updateLoggers();
            appender.stop();
        }
    }

    private static SeleniumBrowser browserWith(String browserType, MutableCapabilities options) {
        return new SeleniumBrowserBuilder().type(browserType).options(options).build();
    }

    private static MutableCapabilities remoteOptions(String browserType) {
        return new SeleniumBrowserBuilder().type(browserType).build().remoteOptions(browserType);
    }

    private static Map<String, Object> chromiumPrefs(MutableCapabilities options, String capability) {
        Object capabilityValue = options.asMap().get(capability);
        if (!(capabilityValue instanceof Map<?, ?> capabilityMap)) {
            return Map.of();
        }
        Object prefs = capabilityMap.get("prefs");
        if (!(prefs instanceof Map<?, ?> prefsMap)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        prefsMap.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private static List<String> chromeArgs(ChromeOptions options) {
        return capabilityArgs(options, ChromeOptions.CAPABILITY);
    }

    private static List<String> edgeArgs(EdgeOptions options) {
        return capabilityArgs(options, EdgeOptions.CAPABILITY);
    }

    private static List<String> firefoxArgs(FirefoxOptions options) {
        return capabilityArgs(options, "moz:firefoxOptions");
    }

    @SuppressWarnings("unchecked")
    private static List<String> capabilityArgs(MutableCapabilities options, String capability) {
        // Selenium currently includes an "args" entry even when empty - guard against future versions omitting it.
        Object capabilityValue = options.asMap().get(capability);
        if (!(capabilityValue instanceof Map)) {
            return List.of();
        }

        Object args = ((Map<String, Object>) capabilityValue).get("args");
        if (!(args instanceof List)) {
            return List.of();
        }

        return (List<String>) args;
    }

    private static final class CapturingAppender extends AbstractAppender {

        private final List<LogEvent> events = new CopyOnWriteArrayList<>();

        private CapturingAppender() {
            super("SeleniumBrowserOptionsTestAppender", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            events.add(event.toImmutable());
        }
    }
}
