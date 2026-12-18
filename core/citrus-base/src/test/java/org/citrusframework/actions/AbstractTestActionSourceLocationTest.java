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

package org.citrusframework.actions;

import org.citrusframework.TestSourceLocation;
import org.citrusframework.container.Sequence;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class AbstractTestActionSourceLocationTest {

    @Test
    void builderLocationIsCopiedToAction() {
        var location = new TestSourceLocation("orders.citrus.it.yaml", 23, 5);

        EchoAction action = new EchoAction.Builder().message("hi").sourceLocation(location).build();

        assertThat(action.getSourceLocation()).isEqualTo(location);
    }

    @Test
    void containerBuilderLocationIsCopiedToContainer() {
        var location = new TestSourceLocation("orders.citrus.it.yaml", 10);

        Sequence container = new Sequence.Builder().sourceLocation(location).build();

        assertThat(container.getSourceLocation()).isEqualTo(location);
    }

    @Test
    void locationIsNullByDefaultAndSettableOnAction() {
        EchoAction action = new EchoAction.Builder().message("hi").build();
        assertThat(action.getSourceLocation()).isNull();

        var location = new TestSourceLocation("test.yaml", 7);
        action.setSourceLocation(location);

        assertThat(action.getSourceLocation()).isEqualTo(location);
    }
}
