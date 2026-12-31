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

import org.citrusframework.api.common.ShutdownPhase;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.AbstractEndpoint;
import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.Message;
import org.citrusframework.messaging.Consumer;
import org.citrusframework.messaging.Producer;
import org.citrusframework.selenium.actions.SeleniumAction;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;
import org.htmlunit.BrowserVersion;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.MutableCapabilities;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.firefox.FirefoxProfile;
import org.openqa.selenium.htmlunit.HtmlUnitDriver;
import org.openqa.selenium.ie.InternetExplorerDriver;
import org.openqa.selenium.ie.InternetExplorerOptions;
import org.openqa.selenium.remote.Browser;
import org.openqa.selenium.remote.CapabilityType;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.remote.UnreachableBrowserException;
import org.openqa.selenium.safari.SafariDriver;
import org.openqa.selenium.safari.SafariOptions;
import org.openqa.selenium.support.events.EventFiringDecorator;
import org.openqa.selenium.support.events.WebDriverListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.htmlunit.BrowserVersion.CHROME;
import static org.htmlunit.BrowserVersion.EDGE;
import static org.htmlunit.BrowserVersion.FIREFOX;
import static org.htmlunit.BrowserVersion.FIREFOX_ESR;

/**
 * Selenium browser provides access to web driver and initializes Selenium environment from endpoint configuration.
 *
 * @since 2.7
 */
public class SeleniumBrowser extends AbstractEndpoint implements AddressableEndpoint, Producer, ShutdownPhase {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(SeleniumBrowser.class);

    /** Selenium web driver */
    private WebDriver webDriver;

    /** The web driver is not created by this browser, so its address is not known */
    private boolean customWebDriver;

    /** Temporary storage */
    private final Path temporaryStorage;

    /**
     * Default constructor initializing endpoint configuration.
     */
    public SeleniumBrowser() {
        this(new SeleniumBrowserConfiguration());
    }

    /**
     * Default constructor using endpoint configuration.
     */
    public SeleniumBrowser(SeleniumBrowserConfiguration endpointConfiguration) {
        super(endpointConfiguration);
        temporaryStorage = createTemporaryStorage();
    }

    @Override
    public void send(Message message, TestContext context) {
        SeleniumAction action = message.getPayload(SeleniumAction.class);
        action.execute(context);

        logger.debug("Selenium action successfully executed");
    }

    /**
     * Starts the browser and create local or remote web driver.
     */
    @SuppressWarnings("unchecked")
    public void start() {
        if (!isStarted()) {
            if (getEndpointConfiguration().getWebDriver() != null) {
                if (getEndpointConfiguration().getOptions() != null) {
                    logger.warn("Custom web driver is configured - browser options are ignored");
                }
                webDriver = getEndpointConfiguration().getWebDriver();
            } else {
                validateBrowserOptions(getEndpointConfiguration().getBrowserType());

                if (StringUtils.hasText(getEndpointConfiguration().getRemoteServerUrl())) {
                    webDriver = createRemoteWebDriver(getEndpointConfiguration().getBrowserType(), getEndpointConfiguration().getRemoteServerUrl());
                } else {
                    webDriver = createLocalWebDriver(getEndpointConfiguration().getBrowserType());
                }
            }

            if (getEndpointConfiguration().getEventListeners() != null &&
                    !getEndpointConfiguration().getEventListeners().isEmpty()) {
                logger.debug("Add event listeners to web driver: {}", getEndpointConfiguration().getEventListeners().size());
                webDriver = new EventFiringDecorator(getEndpointConfiguration().getEventListeners().toArray(new WebDriverListener[0])).decorate(webDriver);
            }

            // Apply window size and timeouts universally: covers custom, remote and local
            // drivers, and runs after event-listener decoration so manage() calls reach the decorated driver.
            applyWindowSize();
            applyTimeouts();
        } else {
            logger.debug("Browser already started");
        }
    }

    /**
     * Stop the browser when started.
     */
    public void stop() {
        if (isStarted()) {
            logger.info("Stopping browser {}", webDriver.getCurrentUrl());

            try {
                logger.debug("Trying to close the browser {} ...", webDriver);
                webDriver.quit();
            } catch (UnreachableBrowserException e) {
                // It happens for Firefox. It's ok: browser is already closed.
                logger.warn("Browser is unreachable", e);
            } catch (WebDriverException e) {
                logger.error("Failed to close browser", e);
            }

            webDriver = null;
            customWebDriver = false;
        } else {
            logger.warn("Browser already stopped");
        }
    }

    @Override
    public void destroy() {
        stop();
    }

    /**
     * Deploy resource object from resource folder and return path of deployed
     * file
     *
     * @param fileLocation Resource to deploy to temporary storage
     * @return String containing the filename to which the file is uploaded to.
     */
    public String storeFile(String fileLocation) {
        return storeFile(Resources.create(fileLocation));
    }

    /**
     * Deploy resource object from resource folder and return path of deployed
     * file
     *
     * @param file Resource to deploy to temporary storage
     * @return String containing the filename to which the file is uploaded to.
     */
    public String storeFile(Resource file) {
        try {
            File newFile = new File(temporaryStorage.toFile(), FileUtils.getFileName(file.location()));

            logger.debug("Store file {} to {}", file, newFile);

            org.apache.commons.io.FileUtils.copyFile(file.file(), newFile);

            return newFile.getCanonicalPath();
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to store file: " + file, e);
        }
    }

    /**
     * Retrieve resource object
     *
     * @param filename Resource to retrieve.
     * @return String with the path to the resource.
     */
    public String getStoredFile(String filename) {
        try {
            File stored = new File(temporaryStorage.toFile(), filename);

            if (!stored.exists()) {
                throw new CitrusRuntimeException("Failed to access stored file: " + stored.getCanonicalPath());
            }

            return stored.getCanonicalPath();
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to retrieve file: " + filename, e);
        }
    }

    /**
     * Validates configured browser options against the configured browser type.
     * @param browserType the configured browser type
     */
    void validateBrowserOptions(String browserType) {
        MutableCapabilities configuredOptions = getEndpointConfiguration().getOptions();
        if (configuredOptions == null) {
            return;
        }

        if (Browser.HTMLUNIT.is(browserType)) {
            throw new CitrusRuntimeException(String.format(
                    "Browser options are not supported for browser type '%s'", browserType));
        }

        Class<? extends MutableCapabilities> expectedType = expectedOptionsType(browserType);
        if (expectedType == null) {
            throw new CitrusRuntimeException(String.format(
                    "Unsupported browser type for configured options: %s", browserType));
        }

        if (!expectedType.isInstance(configuredOptions)) {
            throw new CitrusRuntimeException(String.format(
                    "Invalid browser options type '%s' for browser type '%s' - expected '%s'",
                    configuredOptions.getClass().getName(), browserType, expectedType.getSimpleName()));
        }
    }

    private Class<? extends MutableCapabilities> expectedOptionsType(String browserType) {
        if (isChrome(browserType)) {
            return ChromeOptions.class;
        } else if (isEdge(browserType)) {
            return EdgeOptions.class;
        } else if (Browser.FIREFOX.is(browserType)) {
            return FirefoxOptions.class;
        } else if (Browser.SAFARI.is(browserType)) {
            return SafariOptions.class;
        } else if (Browser.IE.is(browserType)) {
            return InternetExplorerOptions.class;
        }

        return null;
    }

    private boolean isChrome(String browserType) {
        return Browser.CHROME.is(browserType) || "googlechrome".equalsIgnoreCase(browserType);
    }

    private boolean isEdge(String browserType) {
        return Browser.EDGE.is(browserType) || "edge".equalsIgnoreCase(browserType);
    }

    private WebDriver createLocalWebDriver(String browserType) {
        if (Browser.FIREFOX.is(browserType)) {
            FirefoxOptions options = firefoxOptions();
            FirefoxProfile firefoxProfile = options.getProfile();

            /* set custom download folder */
            firefoxProfile.setPreference("browser.download.dir", temporaryStorage.toFile().getAbsolutePath());
            options.setProfile(firefoxProfile);
            return new FirefoxDriver(options);
        } else if (Browser.IE.is(browserType)) {
            if (getEndpointConfiguration().getOptions() != null) {
                return new InternetExplorerDriver(ieOptions());
            }
            return new InternetExplorerDriver();
        } else if (isEdge(browserType)) {
            EdgeOptions options = edgeOptions();
            applyChromiumDownloadDefaults(options, EdgeOptions.CAPABILITY);
            return new EdgeDriver(options);
        } else if (Browser.SAFARI.is(browserType)) {
            warnOnUnsupportedBrowserOptions(browserType);
            if (getEndpointConfiguration().getOptions() != null) {
                return new SafariDriver(safariOptions());
            }
            return new SafariDriver();
        } else if (isChrome(browserType)) {
            ChromeOptions options = chromeOptions();
            applyChromiumDownloadDefaults(options, ChromeOptions.CAPABILITY);
            return new ChromeDriver(options);
        } else if (Browser.HTMLUNIT.is(browserType)) {
            return getHtmlUnitDriver();
        }

        throw new CitrusRuntimeException("Unsupported local browser type: " + browserType);
    }

    /**
     * Creates Chrome options from the endpoint configuration.
     * Applies headless mode and additional browser arguments.
     * @return
     */
    ChromeOptions chromeOptions() {
        ChromeOptions options = mergeConfiguredOptions(new ChromeOptions());
        if (getEndpointConfiguration().isHeadless()) {
            options.addArguments("--headless=new");
        }
        options.addArguments(getEndpointConfiguration().getArguments());
        return options;
    }

    /**
     * Creates Edge options from the endpoint configuration.
     * Applies headless mode and additional browser arguments.
     * @return
     */
    EdgeOptions edgeOptions() {
        EdgeOptions options = mergeConfiguredOptions(new EdgeOptions());
        if (getEndpointConfiguration().isHeadless()) {
            options.addArguments("--headless=new");
        }
        options.addArguments(getEndpointConfiguration().getArguments());
        return options;
    }

    /**
     * Creates Firefox options from the endpoint configuration.
     * Applies headless mode and additional browser arguments.
     * @return
     */
    FirefoxOptions firefoxOptions() {
        FirefoxOptions options = mergeConfiguredOptions(new FirefoxOptions());
        if (getEndpointConfiguration().hasFirefoxProfile() || !hasFirefoxOptionsProfile(options)) {
            options.setProfile(getEndpointConfiguration().getFirefoxProfile());
        }
        if (getEndpointConfiguration().isHeadless()) {
            options.addArguments("-headless");
        }
        options.addArguments(getEndpointConfiguration().getArguments());
        applyAcceptInsecureCertsDefault(options);
        return options;
    }

    /**
     * Creates Internet Explorer options merged with configured options.
     * @return
     */
    InternetExplorerOptions ieOptions() {
        return mergeConfiguredOptions(new InternetExplorerOptions());
    }

    /**
     * Creates Safari options merged with configured options.
     * @return
     */
    SafariOptions safariOptions() {
        return mergeConfiguredOptions(new SafariOptions());
    }

    private boolean hasFirefoxOptionsProfile(FirefoxOptions options) {
        Object firefoxOptions = options.getCapability(FirefoxOptions.FIREFOX_OPTIONS);
        return firefoxOptions instanceof Map<?, ?> map && map.get("profile") != null;
    }

    @SuppressWarnings("unchecked")
    private <T extends MutableCapabilities> T mergeConfiguredOptions(T options) {
        MutableCapabilities configuredOptions = getEndpointConfiguration().getOptions();
        if (configuredOptions != null) {
            return (T) options.merge(configuredOptions);
        }
        return options;
    }

    private void applyAcceptInsecureCertsDefault(MutableCapabilities options) {
        if (!options.asMap().containsKey(CapabilityType.ACCEPT_INSECURE_CERTS)) {
            options.setCapability(CapabilityType.ACCEPT_INSECURE_CERTS, true);
        }
    }

    private void applyChromiumDownloadDefaults(MutableCapabilities options, String capabilityKey) {
        Map<String, Object> prefs = new LinkedHashMap<>();
        Object capabilityValue = options.asMap().get(capabilityKey);
        if (capabilityValue instanceof Map<?, ?> capabilityMap) {
            Object configuredPrefs = capabilityMap.get("prefs");
            if (configuredPrefs instanceof Map<?, ?> prefsMap) {
                prefsMap.forEach((key, value) -> prefs.put(String.valueOf(key), value));
            }
        }

        if (!prefs.containsKey("download.default_directory")) {
            prefs.put("download.default_directory", temporaryStorage.toFile().getAbsolutePath());
        }
        if (!prefs.containsKey("download.prompt_for_download")) {
            prefs.put("download.prompt_for_download", false);
        }

        if (options instanceof ChromeOptions chromeOptions) {
            chromeOptions.setExperimentalOption("prefs", prefs);
        } else if (options instanceof EdgeOptions edgeOptions) {
            edgeOptions.setExperimentalOption("prefs", prefs);
        }
    }

    /**
     * Logs a warning when headless mode or browser arguments are configured for a browser type
     * that does not support these options. The configured options are ignored in this case.
     * @param browserType
     */
    void warnOnUnsupportedBrowserOptions(String browserType) {
        if (getEndpointConfiguration().isHeadless() || !getEndpointConfiguration().getArguments().isEmpty()) {
            logger.warn("Browser type '{}' does not support headless mode or browser arguments - configured browser options are ignored", browserType);
        }
    }

    /**
     * Applies the configured browser window size to the started web driver.
     * Expects the window size in the form WIDTHxHEIGHT (e.g. 1280x800).
     */
    void applyWindowSize() {
        if (StringUtils.hasText(getEndpointConfiguration().getWindowSize())) {
            String windowSize = getEndpointConfiguration().getWindowSize().trim();
            String[] size = windowSize.split("x", -1);
            if (size.length != 2) {
                throw new CitrusRuntimeException(String.format(
                        "Invalid browser window size '%s' - expected format WIDTHxHEIGHT (e.g. 1280x800)", windowSize));
            }

            try {
                Dimension dimension = new Dimension(Integer.parseInt(size[0].trim()), Integer.parseInt(size[1].trim()));
                logger.debug("Set browser window size to {}", windowSize);
                webDriver.manage().window().setSize(dimension);
            } catch (NumberFormatException e) {
                throw new CitrusRuntimeException(String.format(
                        "Invalid browser window size '%s' - expected format WIDTHxHEIGHT (e.g. 1280x800)", windowSize), e);
            }
        }
    }

    /**
     * Applies the configured page load and script timeouts to the started web driver.
     */
    void applyTimeouts() {
        if (getEndpointConfiguration().getImplicitWait() != null
                && getEndpointConfiguration().getImplicitWait() >= 0L) {
            Duration implicitWait = Duration.ofMillis(getEndpointConfiguration().getImplicitWait());
            logger.debug("Set browser implicit wait timeout to {}", implicitWait);
            webDriver.manage().timeouts().implicitlyWait(implicitWait);
        }

        if (getEndpointConfiguration().getPageLoadTimeout() != null
                && getEndpointConfiguration().getPageLoadTimeout() >= 0L) {
            Duration pageLoadTimeout = Duration.ofMillis(getEndpointConfiguration().getPageLoadTimeout());
            logger.debug("Set browser page load timeout to {}", pageLoadTimeout);
            webDriver.manage().timeouts().pageLoadTimeout(pageLoadTimeout);
        }

        if (getEndpointConfiguration().getScriptTimeout() != null
                && getEndpointConfiguration().getScriptTimeout() >= 0L) {
            Duration scriptTimeout = Duration.ofMillis(getEndpointConfiguration().getScriptTimeout());
            logger.debug("Set browser script timeout to {}", scriptTimeout);
            webDriver.manage().timeouts().scriptTimeout(scriptTimeout);
        }
    }

    private HtmlUnitDriver getHtmlUnitDriver() {
        BrowserVersion browserVersion = htmlUnitBrowserVersion(getEndpointConfiguration().getVersion());

        HtmlUnitDriver htmlUnitDriver;
        if (browserVersion != null) {
            htmlUnitDriver = new HtmlUnitDriver(browserVersion, getEndpointConfiguration().isJavaScript());
        } else {
            htmlUnitDriver = new HtmlUnitDriver(getEndpointConfiguration().isJavaScript());
        }

        return htmlUnitDriver;
    }

    /**
     * Maps the configured browser version to the HtmlUnit browser emulation.
     * @param version the configured browser version
     * @return the HtmlUnit browser version or null to use the HtmlUnit default browser
     */
    static BrowserVersion htmlUnitBrowserVersion(String version) {
        if (version == null) {
            return null;
        }

        return switch (version) {
            case "FIREFOX" -> FIREFOX;
            case "FIREFOX_78", "FIREFOX_ESR" -> FIREFOX_ESR;
            case "CHROME" -> CHROME;
            case "EDGE" -> EDGE;
            case "INTERNET_EXPLORER" -> {
                logger.warn("HtmlUnit browser version '{}' is no longer supported - using HtmlUnit default browser emulation", version);
                yield null;
            }
            default -> null;
        };
    }

    /**
     * Creates remote web driver.
     * @param browserType
     * @param serverAddress
     * @return
     * @throws MalformedURLException
     */
    private RemoteWebDriver createRemoteWebDriver(String browserType, String serverAddress) {
        try {
            return new RemoteWebDriver(URI.create(serverAddress).toURL(), remoteOptions(browserType));
        } catch (IllegalArgumentException | MalformedURLException e) {
            throw new CitrusRuntimeException("Failed to access remote server", e);
        }
    }

    /**
     * Builds effective options for a remote browser, applying browser conveniences and legacy defaults.
     * @param browserType
     * @return
     */
    MutableCapabilities remoteOptions(String browserType) {
        if (Browser.FIREFOX.is(browserType)) {
            return firefoxOptions();
        } else if (Browser.IE.is(browserType)) {
            InternetExplorerOptions options = ieOptions();
            applyAcceptInsecureCertsDefault(options);
            return options;
        } else if (isEdge(browserType)) {
            EdgeOptions options = edgeOptions();
            applyAcceptInsecureCertsDefault(options);
            return options;
        } else if (isChrome(browserType)) {
            ChromeOptions options = chromeOptions();
            applyAcceptInsecureCertsDefault(options);
            return options;
        } else if (Browser.SAFARI.is(browserType)) {
            return safariOptions();
        }

        throw new CitrusRuntimeException("Unsupported remote browser type: " + browserType);
    }

    /**
     * Creates temporary storage.
     * @return
     */
    private Path createTemporaryStorage() {
        try {
            Path tempDir = Files.createTempDirectory("selenium");
            tempDir.toFile().deleteOnExit();

            logger.debug("Download storage location is: {}", tempDir);
            return tempDir;
        } catch (IOException e) {
            throw new CitrusRuntimeException("Could not create temporary storage", e);
        }
    }

    /**
     * Gets the web driver.
     * @return
     */
    public WebDriver getWebDriver() {
        return webDriver;
    }

    /**
     * Sets the webDriver.
     *
     * @param webDriver
     */
    public void setWebDriver(WebDriver webDriver) {
        this.webDriver = webDriver;
        this.customWebDriver = webDriver != null;
    }

    /**
     * Gets the started state of the web driver.
     * @return
     */
    public boolean isStarted() {
        return webDriver != null;
    }

    @Override
    public SeleniumBrowserConfiguration getEndpointConfiguration() {
        return (SeleniumBrowserConfiguration) super.getEndpointConfiguration();
    }

    @Override
    public String getEndpointAddress() {
        // only a remote browser has an address
        boolean custom = customWebDriver || getEndpointConfiguration().getWebDriver() != null;
        return custom ? null : getEndpointConfiguration().getRemoteServerUrl();
    }

    @Override
    public Producer createProducer() {
        return this;
    }

    @Override
    public Consumer createConsumer() {
        throw new UnsupportedOperationException("Selenium browser must not be used as message consumer");
    }
}
