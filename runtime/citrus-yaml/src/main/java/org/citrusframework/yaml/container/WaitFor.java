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

package org.citrusframework.yaml.container;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.condition.ActionCondition;
import org.citrusframework.api.condition.Condition;
import org.citrusframework.condition.FileCondition;
import org.citrusframework.condition.HttpCondition;
import org.citrusframework.condition.MessageCondition;
import org.citrusframework.container.Wait;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.util.StringUtils;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.yaml.TestActions;

@SchemaType(oneOf = { "message", "http", "file", "action" }, description = "Wait condition that pauses test execution until a condition is met.")
public class WaitFor implements TestActionBuilder<Wait>, ReferenceResolverAware {

    private final Wait.Builder<Condition> builder = new Wait.Builder<>();

    private TestActionBuilder<?> action;
    private ReferenceResolver referenceResolver;

    @Override
    public Wait build() {
        if (action != null) {
            if (action instanceof ReferenceResolverAware) {
                ((ReferenceResolverAware) action).setReferenceResolver(referenceResolver);
            }

            ActionCondition condition = new ActionCondition();
            condition.setAction(action.build());
            builder.condition(condition);
        }

        return builder.build();
    }

    @SchemaProperty(advanced = true, description = "Test action description printed when the action is executed.")
    public void setDescription(String value) {
        builder.description(value);
    }

    @SchemaProperty(description = "Waits for the test action to complete.")
    public void setAction(TestActions action) {
        this.action = action.get();
    }

    @SchemaProperty(description = "Wait for given message to exist in message store.")
    public void setMessage(Message message) {
        MessageCondition condition = new MessageCondition();
        condition.setMessageName(message.name);
        builder.condition(condition);
    }

    @SchemaProperty(description = "Wait for given file path to exist.")
    public void setFile(File file) {
        FileCondition condition = new FileCondition();
        condition.setFilePath(file.path);
        builder.condition(condition);
    }

    @SchemaProperty(description = "Wait for given Http endpoint to return a proper response code.")
    public void setHttp(Http http) {
        HttpCondition condition = new HttpCondition();
        condition.setUrl(http.url);

        String method = http.method;
        if (StringUtils.hasText(method)) {
            condition.setMethod(method);
        }

        String statusCode = http.status;
        if (StringUtils.hasText(statusCode)) {
            condition.setHttpResponseCode(statusCode);
        }

        String timeout = http.timeout;
        if (StringUtils.hasText(timeout)) {
            condition.setTimeout(timeout);
        }
        builder.condition(condition);
    }

    @SchemaProperty(description = "Time to wait for the condition to become satisfied.")
    public void setTimeout(String milliseconds) {
        builder.milliseconds(milliseconds);
    }

    @SchemaProperty(description = "Interval in milliseconds to check for the given wait condition.")
    public void setInterval(String interval) {
        builder.interval(interval);
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    public static class File {

        protected String path;

        public String getPath() {
            return path;
        }

        @SchemaProperty(description = "File path to evaluate.")
        public void setPath(String value) {
            this.path = value;
        }

    }

    public static class Http {

        protected String url;
        protected String method;
        protected String status;
        protected String timeout;

        public String getUrl() {
            return url;
        }

        @SchemaProperty(description = "Http request URL.")
        public void setUrl(String value) {
            this.url = value;
        }

        public String getMethod() {
            return method;
        }

        @SchemaProperty(description = "The Http request method to use.")
        public void setMethod(String value) {
            this.method = value;
        }

        public String getStatus() {
            return status;
        }

        @SchemaProperty(description = "The expected Http status code.")
        public void setStatus(String value) {
            this.status = value;
        }

        public String getTimeout() {
            return timeout;
        }

        @SchemaProperty(description = "Http request timeout.")
        public void setTimeout(String value) {
            this.timeout = value;
        }

    }

    public static class Message {

        protected String name;

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "Message name in the message store.")
        public void setName(String value) {
            this.name = value;
        }
    }
}
