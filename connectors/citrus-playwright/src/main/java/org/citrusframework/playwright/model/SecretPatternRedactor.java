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

package org.citrusframework.playwright.model;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.citrusframework.log.CitrusLogSettings;

/**
 * Redacts secret values from diagnostics.
 *
 * <p>Default name patterns come exclusively from the Citrus-wide log masking
 * configuration ({@code citrus.logger.mask.keywords}, default {@code
 * password,secret,secretKey}) and the mask value mirrors {@code
 * citrus.logger.mask.value}. Endpoint-specific patterns extend the defaults per
 * browser and additionally scrub their literal occurrences from free text.</p>
 */
public class SecretPatternRedactor {

    public static final String MASK = CitrusLogSettings.getLogMaskValue();

    private static List<String> defaultPatterns() {
        return CitrusLogSettings.getLogMaskKeywords().stream()
                .filter(keyword -> keyword != null && !keyword.isBlank())
                .map(keyword -> keyword.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    private final List<String> patterns;
    private final List<Pattern> assignmentPatterns;
    private final List<Pattern> literalValuePatterns;

    /**
     * Creates a redactor with the citrus.logger mask keywords only.
     */
    public SecretPatternRedactor() {
        this(List.of());
    }

    /**
     * Creates a redactor with the configured mask keywords and additional name patterns.
     *
     * @param additionalPatterns extra case-insensitive name fragments
     */
    public SecretPatternRedactor(Collection<String> additionalPatterns) {
        this(additionalPatterns, List.of());
    }

    /**
     * Creates a redactor with the configured mask keywords, additional name patterns,
     * and literal secrets that are only masked as values in free text. Literal secrets
     * never become secret-name patterns, so they cannot mask unrelated header, query,
     * or storage names.
     *
     * @param additionalPatterns extra case-insensitive name fragments
     * @param literalSecrets literal values to mask in text only
     */
    public SecretPatternRedactor(Collection<String> additionalPatterns, Collection<String> literalSecrets) {
        List<String> values = new ArrayList<>(defaultPatterns());
        List<String> literals = new ArrayList<>();
        if (additionalPatterns != null) {
            additionalPatterns.stream()
                    .filter(pattern -> pattern != null && !pattern.isBlank())
                    .map(pattern -> pattern.toLowerCase(Locale.ROOT))
                    .forEach(pattern -> {
                        values.add(pattern);
                        literals.add(pattern);
                    });
        }
        if (literalSecrets != null) {
            literalSecrets.stream()
                    .filter(pattern -> pattern != null && !pattern.isBlank())
                    .map(pattern -> pattern.toLowerCase(Locale.ROOT))
                    .forEach(literals::add);
        }
        this.patterns = List.copyOf(values);
        this.assignmentPatterns = values.stream()
                .map(SecretPatternRedactor::assignmentPattern)
                .toList();
        this.literalValuePatterns = literals.stream()
                .map(pattern -> Pattern.compile(Pattern.quote(pattern), Pattern.CASE_INSENSITIVE))
                .toList();
    }

    /**
     * Redacts secret query parameter values from a URL.
     *
     * @param value URL value
     * @return sanitized URL
     */
    public String sanitizeUrl(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        int queryStart = value.indexOf('?');
        if (queryStart < 0) {
            return value;
        }
        int fragmentStart = value.indexOf('#', queryStart);
        String prefix = value.substring(0, queryStart + 1);
        String query = fragmentStart < 0 ? value.substring(queryStart + 1) : value.substring(queryStart + 1, fragmentStart);
        String fragment = fragmentStart < 0 ? "" : value.substring(fragmentStart);
        return prefix + sanitizeQuery(query) + fragment;
    }

    /**
     * Redacts secret header values.
     *
     * @param source source headers
     * @return sanitized headers in source iteration order
     */
    public Map<String, String> sanitizeHeaders(Map<String, String> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, String> sanitized = new LinkedHashMap<>();
        source.forEach((name, value) -> sanitized.put(name, isSecretName(name) ? maskHeaderValue(value) : value));
        return Collections.unmodifiableMap(sanitized);
    }

    /**
     * Redacts simple name=value pairs embedded in diagnostic text.
     *
     * @param value diagnostic text
     * @return sanitized text
     */
    public String sanitizeText(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        String sanitized = value;
        for (Pattern regex : assignmentPatterns) {
            sanitized = regex.matcher(sanitized).replaceAll("$1" + MASK);
        }
        for (Pattern pattern : literalValuePatterns) {
            sanitized = pattern.matcher(sanitized).replaceAll(MASK);
        }
        return sanitized;
    }

    /**
     * Masks user info, path, query and fragment of every URL in a diagnostic message that
     * has the host and port of the given connection endpoint. Scheme, host and port stay
     * readable, so the failing endpoint can still be told apart from other URLs. URLs with
     * any supported scheme ({@code http}, {@code https}, {@code ws}, {@code wss},
     * {@code extension}, {@code remote-debugging}) and the same host and port are treated as
     * the same endpoint.
     *
     * @param message diagnostic message
     * @param endpoint configured connection endpoint
     * @return sanitized message, or the original message when it is null, the endpoint is
     * not a URL, or the endpoint has no user info, path, query or fragment
     */
    public String sanitizeEndpoint(String message, String endpoint) {
        if (message == null || message.isBlank() || endpoint == null || endpoint.isBlank()) {
            return message;
        }
        URI uri;
        try {
            uri = new URI(endpoint.trim());
        } catch (URISyntaxException e) {
            return message;
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!List.of("http", "https", "ws", "wss", "extension", "remote-debugging").contains(scheme)) {
            return message;
        }
        String host = uri.getHost();
        int port = uri.getPort();
        if (host == null) {
            // registry-based authority, for example a Docker service name with an underscore
            String authority = uri.getRawAuthority();
            if (authority == null) {
                return message;
            }
            String registry = authority.substring(authority.lastIndexOf('@') + 1);
            int colon = registry.startsWith("[") ? registry.indexOf(']', 1) + 1 : registry.lastIndexOf(':');
            if (colon > 0 && colon < registry.length() - 1 && registry.substring(colon + 1).chars().allMatch(Character::isDigit)) {
                host = registry.substring(0, colon);
                port = Integer.parseInt(registry.substring(colon + 1));
            } else {
                host = registry;
            }
        }
        boolean secretFree = uri.getUserInfo() == null
                && (uri.getPath() == null || uri.getPath().isEmpty() || "/".equals(uri.getPath()))
                && uri.getQuery() == null
                && uri.getFragment() == null;
        if (secretFree) {
            return message;
        }
        // the default port of the scheme may be written in the endpoint or in the message only
        int defaultPort = "https".equals(scheme) || "wss".equals(scheme) ? 443
                : "http".equals(scheme) || "ws".equals(scheme) ? 80 : -1;
        String portPattern = defaultPort < 0
                ? (port < 0 ? "" : ":" + port)
                : (port < 0 || port == defaultPort ? "(?::" + defaultPort + ")?" : ":" + port);
        String authority = host + (portPattern.startsWith("(?:") ? "" : portPattern);
        Pattern endpointUrl = Pattern.compile(
                "(https?|wss?|extension|remote-debugging)://((?:[^\\s/@]*@)?" + Pattern.quote(host) + portPattern + ")"
                        + "(?![\\w.\\-:\\]])[^\\s.,;)\\]}\"']*",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = endpointUrl.matcher(message);
        StringBuilder sanitized = new StringBuilder();
        while (matcher.find()) {
            String replacement = matcher.group(1).toLowerCase(Locale.ROOT) + "://" + authority + "/" + MASK;
            matcher.appendReplacement(sanitized, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sanitized);
        return sanitized.toString();
    }

    /**
     * Redacts a value when its name matches a secret pattern.
     *
     * @param name value name
     * @param value value
     * @return redacted or original value
     */
    public String sanitizeNamedValue(String name, String value) {
        return isSecretName(name) ? MASK : sanitizeText(value);
    }

    /**
     * Reports whether a name matches a secret pattern.
     *
     * @param name header, query, cookie, storage, or parameter name
     * @return true when the name should be redacted
     */
    public boolean isSecretName(String name) {
        String normalized = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return patterns.stream().anyMatch(normalized::contains);
    }

    private String sanitizeQuery(String query) {
        String[] pairs = query.split("&", -1);
        for (int i = 0; i < pairs.length; i++) {
            int separator = pairs[i].indexOf('=');
            String name = separator < 0 ? pairs[i] : pairs[i].substring(0, separator);
            if (isSecretName(name)) {
                pairs[i] = name + "=" + MASK;
            }
        }
        return String.join("&", pairs);
    }

    private String maskHeaderValue(String value) {
        if (value != null && value.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
            return "Bearer " + MASK;
        }
        return MASK;
    }

    private static Pattern assignmentPattern(String pattern) {
        return Pattern.compile("([A-Za-z0-9_.-]*" + Pattern.quote(pattern)
                + "[A-Za-z0-9_.-]*\\s*=)\\s*([^;&\\s]+)", Pattern.CASE_INSENSITIVE);
    }
}
