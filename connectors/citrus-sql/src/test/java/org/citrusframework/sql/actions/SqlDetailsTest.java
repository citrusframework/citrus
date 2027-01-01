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

package org.citrusframework.sql.actions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.TestActionDetail;
import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.context.TestContextFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SqlDetailsTest {

    @Test
    void masksNullColumnWhenNameIsSecret() {
        TestActionDetails details = new TestActionDetails();
        TestActionDetails.Recording recording = details.start(TestContextFactory.newInstance().getObject());
        SqlDetails sqlDetails = new SqlDetails(recording, 1);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("ID", 1);
        row.put("PASSWORD", null);
        row.put("PHOTO", null);

        sqlDetails.next("SELECT id, password, photo FROM users");
        sqlDetails.succeeded(List.of(row));

        assertThat(details(details)).containsExactly(
                "statement=SELECT id, password, photo FROM users",
                "rowCount=1",
                "rows.1={ \"ID\": 1, \"PASSWORD\": \"****\", \"PHOTO\": null }");
    }

    @Test
    void doesNotSplitSurrogatePairWhenColumnIsTruncated() {
        TestActionDetails details = new TestActionDetails();
        TestActionDetails.Recording recording = details.start(TestContextFactory.newInstance().getObject());
        SqlDetails sqlDetails = new SqlDetails(recording, 1);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("NAME", "a".repeat(4095) + "😀" + "b");

        sqlDetails.next("SELECT name FROM users");
        sqlDetails.succeeded(List.of(row));

        assertThat(details(details)).containsExactly(
                "statement=SELECT name FROM users",
                "rowCount=1",
                "rows.1={ \"NAME\": \"" + "a".repeat(4095) + "\" }");
    }

    private List<String> details(TestActionDetails details) {
        return details.get().stream().map(TestActionDetail::toString).toList();
    }
}
