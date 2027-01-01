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

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VariableTextTest {

    @Test
    void shouldWriteSimpleValues() {
        UUID uuid = UUID.randomUUID();
        Date date = new Date(0);

        assertThat(VariableText.of("text")).isEqualTo("text");
        assertThat(VariableText.of("")).isEmpty();
        assertThat(VariableText.of(new StringBuilder("text"))).isEqualTo("text");
        assertThat(VariableText.of('c')).isEqualTo("c");
        assertThat(VariableText.of(42)).isEqualTo("42");
        assertThat(VariableText.of(new BigDecimal("1.50"))).isEqualTo("1.50");
        assertThat(VariableText.of(true)).isEqualTo("true");
        assertThat(VariableText.of(TimeUnit.SECONDS)).isEqualTo("SECONDS");
        assertThat(VariableText.of(uuid)).isEqualTo(uuid.toString());
        assertThat(VariableText.of(date)).isEqualTo(date.toString());
        assertThat(VariableText.of(LocalDate.of(2026, 1, 15))).isEqualTo("2026-01-15");
        assertThat(VariableText.of(Instant.EPOCH)).isEqualTo("1970-01-01T00:00:00Z");
        assertThat(VariableText.of(Duration.ofSeconds(5))).isEqualTo("PT5S");
        assertThat(VariableText.of(URI.create("http://localhost"))).isEqualTo("http://localhost");
    }

    @Test
    void shouldLeaveOutOtherObjects() {
        assertThat(VariableText.of(new Object())).isNull();
        assertThat(VariableText.of(new byte[] {1})).isNull();
        assertThat(VariableText.of(List.of("a"))).isNull();
        assertThat(VariableText.of(Map.of("a", "b"))).isNull();
        assertThat(VariableText.of(new IllegalStateException("x"))).isNull();
        assertThat(VariableText.of(null)).isNull();
    }
}
