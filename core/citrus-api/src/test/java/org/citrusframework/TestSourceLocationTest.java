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

package org.citrusframework;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class TestSourceLocationTest {

    @Test
    void exposesFileLineAndColumn() {
        var location = new TestSourceLocation("orders.citrus.it.yaml", 23, 5);

        assertThat(location.getFilePath()).isEqualTo("orders.citrus.it.yaml");
        assertThat(location.getLine()).isEqualTo(23);
        assertThat(location.getColumn()).isEqualTo(5);
        assertThat(location.toString()).isEqualTo("orders.citrus.it.yaml:23:5");
    }

    @Test
    void omitsColumnWhenNotGiven() {
        var location = new TestSourceLocation("orders.citrus.it.yaml", 23);

        assertThat(location.getColumn()).isEqualTo(0);
        assertThat(location.toString()).isEqualTo("orders.citrus.it.yaml:23");
    }

    @Test
    void omitsFilePathWhenNotGiven() {
        assertThat(new TestSourceLocation(null, 23, 5).toString()).isEqualTo("23:5");
        assertThat(new TestSourceLocation("", 23).toString()).isEqualTo("23");
    }

    @Test
    void equalityIsByValue() {
        assertThat(new TestSourceLocation("a.yaml", 1, 2)).isEqualTo(new TestSourceLocation("a.yaml", 1, 2));
        assertThat(new TestSourceLocation("a.yaml", 1, 2)).hasSameHashCodeAs(new TestSourceLocation("a.yaml", 1, 2));
        assertThat(new TestSourceLocation("a.yaml", 1, 2)).isNotEqualTo(new TestSourceLocation("a.yaml", 1, 3));
    }
}
