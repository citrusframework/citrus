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

package org.citrusframework.message;

import org.citrusframework.log.DefaultLogModifier;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DefaultMessagePrinterTest {

    @Test
    public void shouldMaskPayloadBeforeItIsTruncated() {
        String start = "<login><user>" + "x".repeat(2000) + "</user><password>";
        Message message = new DefaultMessage(start + "topsecret".repeat(20) + "</password></login>");

        String printed = new DefaultMessagePrinter(new DefaultLogModifier()).print(message);

        Assertions.assertFalse(printed.contains("topsecret"), printed);
        Assertions.assertTrue(printed.contains("****"), printed);
    }
}
