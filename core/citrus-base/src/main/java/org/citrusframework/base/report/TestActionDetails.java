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

package org.citrusframework.base.report;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import org.citrusframework.TestActionDetail;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.resolver.EndpointUriResolver;
import org.citrusframework.log.CitrusLogSettings;
import org.citrusframework.message.Message;
import org.citrusframework.report.ReportMasker;
import org.citrusframework.util.StringUtils;
import org.citrusframework.util.TestUtils;
import org.citrusframework.variable.VariableUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Collects what a test action did for the flow report. A test action can run several times and in several threads at the
 * same time, so each execution has a recording of its own, which is available in the thread that runs the execution.
 * <p>
 * Recording never fails and does nothing when the flow report is disabled.
 * <p>
 * The report adds the test variables that the action has set as {@code variables.<name>}. Names that start with
 * {@code variables.} or {@code endpoint.} are reserved for Citrus.
 */
public final class TestActionDetails {

    private static final Logger logger = LoggerFactory.getLogger(TestActionDetails.class);

    private static final String ENDPOINT_ADDRESS = "endpoint.address";

    /** An address with a URI scheme, such as http://host or jms:queue, can have query parameters. */
    private static final Pattern URI_ADDRESS = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:(?!\\d+(?:[/?#]|$)).*");

    private static final Recording DISABLED = new Recording(null, variable -> { });

    private final ThreadLocal<Recording> recording = new ThreadLocal<>();

    /**
     * Starts the recording of a new execution in the current thread and forgets the one before.
     */
    public Recording start(TestContext context) {
        if (!TestFlowReporterSettings.isReportEnabled()) {
            recording.remove();
            return DISABLED;
        }

        String testId = TestUtils.getTestId(context);
        Optional<TestFlowReporter> reporter = TestFlowReporter.of(context);
        Set<String> secrets = reporter.map(it -> it.secretsOf(testId)).orElseGet(Set::of);
        Recording started = new Recording(TestFlowReporterSettings.isMaskEnabled()
                ? new ReportMasker(context.getLogModifier(), secrets) : ReportMasker.NONE,
                variable -> reporter.ifPresent(it -> it.maskVariable(testId, variable)));
        recording.set(started);
        return started;
    }

    /**
     * Gets the recording of the current execution in this thread.
     */
    public Recording current() {
        Recording current = recording.get();
        return current == null ? DISABLED : current;
    }

    /**
     * Gets a copy of the details that the latest execution in this thread has recorded.
     */
    public List<TestActionDetail> get() {
        return current().toList();
    }

    /**
     * The details of one execution. A detail that is recorded again keeps its place and gets the new value.
     */
    public static final class Recording {

        /** Null when the recording is disabled */
        private final ReportMasker masker;
        private final Consumer<String> variableMasking;
        private final LinkedHashMap<String, String> details = new LinkedHashMap<>();

        private Recording(ReportMasker masker, Consumer<String> variableMasking) {
            this.masker = masker;
            this.variableMasking = variableMasking;
        }

        /**
         * Tells if anything is recorded, so an action can skip the work for details that nobody reads.
         */
        public boolean isEnabled() {
            return masker != null;
        }

        /**
         * Masks values that hold several secrets with names of their own. Any other detail is masked by its name later on.
         */
        public ReportMasker masker() {
            return isEnabled() ? masker : ReportMasker.NONE;
        }

        /**
         * Records the text of the given value, unless it is null.
         */
        public void add(String name, Object value) {
            safely(() -> put(name, value == null ? null : value.toString()));
        }

        /**
         * Masks the value of a test variable that this execution sets. Needed only when the action knows that the value is
         * a secret, but the name of the variable does not tell, for example the value of a cookie. The value is masked in
         * the following steps of the test, too.
         * @param name the name of the variable, which can be set before or after this call. When its value is no text, number
         *             or other simple value, it has to be set after this call.
         */
        public void maskVariable(String name) {
            safely(() -> variableMasking.accept(VariableUtils.cutOffVariablesPrefix(name)));
        }

        /**
         * Records the endpoint that a test action uses.
         * @param direction outbound when Citrus sends the message, inbound when it receives the message
         * @param endpoint the endpoint, or null when it is given by its URI
         * @param endpointUri endpoint URI or name of the endpoint, both possibly with variables
         */
        public void endpoint(String direction, Endpoint endpoint, String endpointUri, TestContext context) {
            endpointName(endpoint);
            add("endpoint.direction", direction);
            if (endpoint == null && endpointUri != null) {
                safely(() -> {
                    String uri = VariableUtils.replaceVariablesInString(endpointUri, context, false);
                    if (uri.contains(":") && !hasFunction(uri, context)) {
                        put("endpoint.uri", masker.uri(uri));
                    }
                });
            }
        }

        /**
         * Records the name of the endpoint as the first detail.
         */
        public void endpointName(Endpoint endpoint) {
            safely(() -> {
                if (endpoint != null && endpoint.getName() != null) {
                    details.putFirst("endpoint.name", masker.uri(endpoint.getName()));
                }
            });
        }

        /**
         * Records the address of the endpoint without its query, unless the endpoint does not know its address.
         */
        public void endpointAddress(Endpoint endpoint, TestContext context) {
            endpointAddress(endpoint, context, null);
        }

        /**
         * Records the address of the endpoint without its query, unless the endpoint does not know its address
         * or the message goes to another endpoint.
         */
        public void endpointAddress(Endpoint endpoint, TestContext context, Message message) {
            safely(() -> {
                if (!(endpoint instanceof AddressableEndpoint addressable)) {
                    return;
                }

                String configured = addressable.getEndpointAddress();
                if (!StringUtils.hasText(configured)) {
                    return;
                }

                String address = VariableUtils.replaceVariablesInString(configured, context, false);
                if (hasFunction(address, context)) {
                    return;
                }

                String masked = maskAddress(address);
                if (masked == null || !goesTo(message, masked, context)) {
                    return;
                }

                put(ENDPOINT_ADDRESS, masked);
            });
        }

        /**
         * @return true when the message has no endpoint URI header or points to the given address
         */
        private boolean goesTo(Message message, String address, TestContext context) {
            if (message == null) {
                return true;
            }

            Object target = message.getHeader(EndpointUriResolver.ENDPOINT_URI_HEADER_NAME);
            if (target == null) {
                return true;
            }

            String resolved = VariableUtils.replaceVariablesInString(target.toString(), context, false);
            return !hasFunction(resolved, context) && address.equals(maskAddress(resolved));
        }

        /**
         * @return the address, or null when it can have a user info that the masker does not recognize
         */
        private String maskAddress(String address) {
            // replaces known secrets first, so a secret with a question mark is masked before the user info check
            String masked = String.valueOf(masker.detail(ENDPOINT_ADDRESS, address));
            masked = masker.uri(masked);
            boolean masking = masker != ReportMasker.NONE && CitrusLogSettings.isLogModifierEnabled();
            if (masking && masked.contains(":")
                    && masked.replace(CitrusLogSettings.getLogMaskValue() + "@", "").contains("@")) {
                return null;
            }

            if (!URI_ADDRESS.matcher(masked).matches()) {
                return masked;
            }

            int query = masked.indexOf('?');
            return query < 0 ? masked : masked.substring(0, query);
        }

        /**
         * A function can give another result each time, so the value that the test uses is not known.
         */
        private static boolean hasFunction(String text, TestContext context) {
            return context.getFunctionRegistry().getFunctionLibraries().stream()
                    .anyMatch(library -> text.contains(library.getPrefix()));
        }

        private void put(String name, String value) {
            if (value != null) {
                details.put(name, value);
            }
        }

        private void safely(Runnable logic) {
            if (!isEnabled()) {
                return;
            }

            try {
                synchronized (details) {
                    logic.run();
                }
            } catch (RuntimeException | Error e) {
                logFailure(e);
            }
        }

        private List<TestActionDetail> toList() {
            synchronized (details) {
                return details.entrySet().stream()
                        .map((Map.Entry<String, String> detail) -> new TestActionDetail(detail.getKey(), detail.getValue()))
                        .toList();
            }
        }
    }

    /** Leaves out the message of the failure, which can contain a secret */
    static void logFailure(Throwable failure) {
        logger.warn("Unable to collect all details of a test action for the flow report: {}", failure.getClass().getName());
        logger.debug("Failed to collect details of a test action", failure);
    }
}
