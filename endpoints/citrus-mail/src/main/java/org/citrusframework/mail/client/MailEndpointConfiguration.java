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

package org.citrusframework.mail.client;

import jakarta.mail.Authenticator;
import org.citrusframework.endpoint.AbstractEndpointConfiguration;
import org.citrusframework.mail.message.MailMessageConverter;
import org.citrusframework.mail.model.MailMarshaller;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

/**
 * @since 1.4
 */
public class MailEndpointConfiguration extends AbstractEndpointConfiguration {

    /** SMTP host */
    private String host;

    /** SMTP port*/
    private int port = JavaMailSenderImpl.DEFAULT_PORT;

    /** User name */
    private String username;

    /** Password */
    private String password;

    /** An optional username + password authenticator **/
    private Authenticator authenticator;

    /** Protocol */
    private String protocol = JavaMailSenderImpl.DEFAULT_PROTOCOL;

    /** Java mail properties */
    private Properties javaMailProperties = new Properties();

    /** Mail message marshaller converts from XML to mail message object */
    private MailMarshaller marshaller = new MailMarshaller();

    /** Mail message converter */
    private MailMessageConverter messageConverter = new MailMessageConverter();

      /**
     * Gets the mail host.
     * @return the mail host.
     */
    public String getHost() {
        return host;
    }

    /**
     * Set the mail server host, typically an SMTP host.
     * @param host the mail server host.
     */
    public void setHost(String host) {
        this.host = host;
        String protocol = getProtocol();
        if (protocol != null && !protocol.isBlank()) {
            getJavaMailProperties().setProperty("mail." + protocol + ".host", host);
        }
    }

    /**
     * Gets the mail port.
     * @return the mail port.
     */
    public int getPort() {
        return port;
    }

    /**
     * Set the mail server port.
     * Values of 0 or less select the default port of the mail protocol (25 for SMTP).
     * @param port the mail server port.
     */
    public void setPort(int port) {
        this.port = port;

        String protocol = getProtocol();
        if (protocol == null || protocol.isBlank()) {
            return;
        }

        String portProperty = "mail." + protocol + ".port";
        if (port > 0) {
            getJavaMailProperties().setProperty(portProperty, String.valueOf(port));
        } else {
            getJavaMailProperties().remove(portProperty);
        }
    }

    /**
     * Gets the mail username.
     * @return the mail username.
     */
    public String getUsername() {
        return username;
    }

    /**
     * Set the username for accessing the mail host. The underlying mail session
     * has to be configured with the property <code>"mail.smtp.auth"</code> set to
     * <code>true</code>.
     * @param username the username for accessing the mail host.
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * Gets the mail password.
     * @return the mail password.
     */
    public String getPassword() {
        return password;
    }

    /**
     * Set the password for accessing the mail host. Underlying mail seesion
     * has to be configured with the property <code>"mail.smtp.auth"</code> set to
     * <code>true</code>.
     * @param password the password for accessing the mail host.
     */
    public void setPassword(String password) {
        this.password = password;
    }

    /**
     * Gets the authenticator.
     * @return The authenticator.
     */
    public Authenticator getAuthenticator() {
        return authenticator;
    }

    /**
     * Sets the authenticator.
     * @param authenticator the authenticator.
     */
    public void setAuthenticator(Authenticator authenticator) {
        this.authenticator = authenticator;
    }

    /**
     * Gets the mail protocol.
     * @return the mail protocol.
     */
    public String getProtocol() {
        return protocol;
    }

    /**
     * Set the mailing protocol used to send mails, "smtp" or "smtps". Default is "smtp".
     * Host and port that have been set before also apply to the new protocol.
     * @param protocol the mailing protocol.
     */
    public void setProtocol(String protocol) {
        String previousProtocol = this.protocol;
        this.protocol = protocol;

        if (previousProtocol != null && !previousProtocol.equals(protocol)) {
            removeHostAndPortProperties(previousProtocol);
        }

        if (protocol == null || protocol.isBlank()) {
            return;
        }

        if (host != null) {
            setHost(host);
        }
        if (port > 0) {
            setPort(port);
        }
    }

    private void removeHostAndPortProperties(String protocol) {
        Properties properties = getJavaMailProperties();

        String hostProperty = "mail." + protocol + ".host";
        if (host != null && host.equals(properties.getProperty(hostProperty))) {
            properties.remove(hostProperty);
        }

        String portProperty = "mail." + protocol + ".port";
        if (port > 0 && String.valueOf(port).equals(properties.getProperty(portProperty))) {
            properties.remove(portProperty);
        }
    }

    /**
     * Gets the mail properties.
     * @return the mail properties.
     */
    public Properties getJavaMailProperties() {
        return javaMailProperties;
    }

    /**
     * Set JavaMail properties for the mail session such as <code>"mail.smtp.auth"</code>
     * when using username and password. New session is created when properties are set.
     * @param javaMailProperties all mailing properties.
     */
    public void setJavaMailProperties(Properties javaMailProperties) {
        this.javaMailProperties = javaMailProperties;
    }

    /**
     * Gets the mail message marshaller implementation.
     * @return the mail message marshaller.
     */
    public MailMarshaller getMarshaller() {
        return marshaller;
    }

    /**
     * Sets the mail message marshaller implementation.
     * @param marshaller the mail message marshaller.
     */
    public void setMarshaller(MailMarshaller marshaller) {
        this.marshaller = marshaller;
    }

    /**
     * Gets the mail message converter.
     * @return the mail message converter.
     */
    public MailMessageConverter getMessageConverter() {
        return messageConverter;
    }

    /**
     * Sets the mail message converter.
     * @param messageConverter the mail message converter.
     */
    public void setMessageConverter(MailMessageConverter messageConverter) {
        this.messageConverter = messageConverter;
    }
}
