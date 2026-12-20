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

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.endpoint.AbstractEndpointConfiguration;
import org.openqa.selenium.MutableCapabilities;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.firefox.FirefoxProfile;
import org.openqa.selenium.remote.Browser;
import org.openqa.selenium.support.events.WebDriverListener;

/**
 * @since 2.7
 */
public class SeleniumBrowserConfiguration extends AbstractEndpointConfiguration {

    /** Browser type */
    private String browserType = Browser.HTMLUNIT.browserName();

    /** Enable Javascript */
    private boolean javaScript = true;

    /** Start page url */
    private String startPageUrl;

    /** Selenium remote server url */
    private String remoteServerUrl;

    /** Browser version */
    private String version = "FIREFOX";

    /** Web driver event listeners */
    private List<WebDriverListener> eventListeners = new ArrayList<>();

    /** Custom web driver instance */
    private WebDriver webDriver;

    /** Run the browser without a visible window (Chrome, Edge, Firefox) */
    private boolean headless;

    /** Additional browser command-line arguments (Chrome, Edge, Firefox) */
    private List<String> arguments = new ArrayList<>();

    /** Browser window size in the form WIDTHxHEIGHT, applied after the browser starts */
    private String windowSize;

    /** Page load timeout in milliseconds, applied after the browser starts (null keeps the driver default) */
    private Long pageLoadTimeout;

    /** Script timeout in milliseconds, applied after the browser starts (null keeps the driver default) */
    private Long scriptTimeout;

    /** Optional firefox profile */
    private FirefoxProfile firefoxProfile;

    /** Optional browser specific options and capabilities */
    private MutableCapabilities options;

    /** Implicit wait timeout in milliseconds (null keeps the driver default) */
    private Long implicitWait;

    /**
     * Gets the javaScript enabled property.
     * @return
     */
    public boolean isJavaScript() {
        return javaScript;
    }

    /**
     * Sets the javaScript enabled property.
     * @param javaScript
     */
    public void setJavaScript(boolean javaScript) {
        this.javaScript = javaScript;
    }

    /**
     * Gets the browser type.
     * @return
     */
    public String getBrowserType() {
        return browserType;
    }

    /**
     * Sets the browser type.
     * @param browserType
     */
    public void setBrowserType(String browserType) {
        this.browserType = browserType;
    }

    /**
     * Gets the start page url.
     * @return
     */
    public String getStartPageUrl() {
        return startPageUrl;
    }

    /**
     * Sets the start page url.
     * @param startPageUrl
     */
    public void setStartPageUrl(String startPageUrl) {
        this.startPageUrl = startPageUrl;
    }

    /**
     * Gets the remote server url.
     * @return
     */
    public String getRemoteServerUrl() {
        return remoteServerUrl;
    }

    /**
     * Sets the remote server url.
     * @param remoteServerUrl
     */
    public void setRemoteServerUrl(String remoteServerUrl) {
        this.remoteServerUrl = remoteServerUrl;
    }

    /**
     * Gets the event listeners.
     * @return
     */
    public List<WebDriverListener> getEventListeners() {
        return eventListeners;
    }

    /**
     * Sets the event listeners.
     * @param eventListeners
     */
    public void setEventListeners(List<WebDriverListener> eventListeners) {
        this.eventListeners = eventListeners;
    }

    /**
     * Gets version.
     * @return
     */
    public String getVersion() {
        return version;
    }

    /**
     * Sets version.
     * @param version
     */
    public void setVersion(String version) {
        this.version = version;
    }

    /**
     * Gets the webDriver.
     * @return
     */
    public WebDriver getWebDriver() {
        return webDriver;
    }

    /**
     * Sets the webDriver.
     * @param webDriver
     */
    public void setWebDriver(WebDriver webDriver) {
        this.webDriver = webDriver;
    }

    /**
     * Gets the headless flag.
     * @return
     */
    public boolean isHeadless() {
        return headless;
    }

    /**
     * Sets the headless flag.
     * @param headless
     */
    public void setHeadless(boolean headless) {
        this.headless = headless;
    }

    /**
     * Gets the browser command-line arguments.
     * @return
     */
    public List<String> getArguments() {
        return arguments;
    }

    /**
     * Sets the browser command-line arguments.
     * @param arguments
     */
    public void setArguments(List<String> arguments) {
        this.arguments = arguments == null ? new ArrayList<>() : arguments;
    }

    /**
     * Gets the window size.
     * @return
     */
    public String getWindowSize() {
        return windowSize;
    }

    /**
     * Sets the window size.
     * @param windowSize
     */
    public void setWindowSize(String windowSize) {
        this.windowSize = windowSize;
    }

    /**
     * Gets the page load timeout.
     * @return
     */
    public Long getPageLoadTimeout() {
        return pageLoadTimeout;
    }

    /**
     * Sets the page load timeout.
     * @param pageLoadTimeout
     */
    public void setPageLoadTimeout(Long pageLoadTimeout) {
        this.pageLoadTimeout = pageLoadTimeout;
    }

    /**
     * Gets the script timeout.
     * @return
     */
    public Long getScriptTimeout() {
        return scriptTimeout;
    }

    /**
     * Sets the script timeout.
     * @param scriptTimeout
     */
    public void setScriptTimeout(Long scriptTimeout) {
        this.scriptTimeout = scriptTimeout;
    }

    /**
     * Gets the firefoxProfile.
     *
     * @return
     */
    public FirefoxProfile getFirefoxProfile() {
        if (firefoxProfile == null) {
            firefoxProfile = new FirefoxProfile();

            /* default download folder, set to 2 to use custom download folder */
            firefoxProfile.setPreference("browser.download.folderList", 2);

            /* comma separated list if MIME types to save without asking */
            firefoxProfile.setPreference("browser.helperApps.neverAsk.saveToDisk", "text/plain");

            /* do not show download manager */
            firefoxProfile.setPreference("browser.download.manager.showWhenStarting", false);
        }

        return firefoxProfile;
    }

    /**
     * Sets the firefoxProfile.
     *
     * @param firefoxProfile
     */
    public void setFirefoxProfile(FirefoxProfile firefoxProfile) {
        this.firefoxProfile = firefoxProfile;
    }

    /**
     * Checks whether a Firefox profile has been explicitly configured.
     * @return true when a profile was configured
     */
    boolean hasFirefoxProfile() {
        return firefoxProfile != null;
    }

    /**
     * Gets the browser options.
     * @return
     */
    public MutableCapabilities getOptions() {
        return options;
    }

    /**
     * Sets the browser options.
     * @param options
     */
    public void setOptions(MutableCapabilities options) {
        this.options = options;
    }

    /**
     * Gets the implicit wait timeout.
     * @return
     */
    public Long getImplicitWait() {
        return implicitWait;
    }

    /**
     * Sets the implicit wait timeout.
     * @param implicitWait
     */
    public void setImplicitWait(Long implicitWait) {
        this.implicitWait = implicitWait;
    }
}
