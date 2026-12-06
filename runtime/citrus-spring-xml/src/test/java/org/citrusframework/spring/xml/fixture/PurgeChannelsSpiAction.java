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

package org.citrusframework.spring.xml.fixture;

import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.EchoAction;

@XmlRootElement(name = "purge-channels", namespace = "http://citrusframework.org/schema/xml/testcase")
public class PurgeChannelsSpiAction implements TestActionBuilder<EchoAction> {

    private Channel channel;

    @XmlElement(namespace = "http://citrusframework.org/schema/xml/testcase")
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public EchoAction build() {
        return new EchoAction.Builder().message(channel.name).build();
    }

    public static class Channel {
        @XmlAttribute
        private String name;
    }
}
