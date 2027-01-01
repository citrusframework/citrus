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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.citrusframework.TestAction;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.base.report.TestFlowReporter;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.yaml.snakeyaml.Yaml;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies what the SQL actions tell in the flow report.
 */
@Isolated("Sets the JVM-wide flow report system properties")
class SqlFlowReportTest {

    private static final String ROWS_PROPERTY = "citrus.test.flow.report.sql.rows";

    private final SingleConnectionDataSource dataSource = new SingleConnectionDataSource("jdbc:hsqldb:mem:flowreport", "sa", "", true);
    private final TestFlowReporter reporter = new TestFlowReporter();
    private final TestContext context = TestContextFactory.newInstance().getObject();
    private final DefaultTestCase test = new DefaultTestCase();

    @BeforeEach
    void createTable() {
        new JdbcTemplate(dataSource).execute("CREATE TABLE users (id INT, name VARCHAR(5000), password VARCHAR(50), photo VARBINARY(10))");
        test.setName("SqlFlowReportTest");
        context.getTestListeners().addTestListener(reporter);
        context.getTestActionListeners().addTestActionListener(reporter);
    }

    @AfterEach
    void dropTable() {
        new JdbcTemplate(dataSource).execute("DROP TABLE users");
        dataSource.destroy();
    }

    @Test
    void reportsResolvedStatements() {
        context.setVariable("name", "joe");

        run(new ExecuteSQLAction.Builder().dataSource(dataSource)
                .statement("INSERT INTO users (id, name) VALUES (1, '${name}');").build(),
            new ExecuteSQLAction.Builder().dataSource(dataSource)
                .statement("UPDATE users SET name = 'x' WHERE id = 1")
                .statement("UPDATE users SET password = 'topsecret' WHERE id = 1").build());

        assertThat(details(0)).containsExactly("statement=INSERT INTO users (id, name) VALUES (1, 'joe')");
        assertThat(details(1)).containsExactly(
                "statement.1=UPDATE users SET name = 'x' WHERE id = 1",
                "statement.2=UPDATE users SET password = '****' WHERE id = 1");
    }

    @Test
    void reportsRowsOfQuery() {
        insert(1, "joe", "topsecret");
        insert(2, "say \"hi\", a=b", null);
        new JdbcTemplate(dataSource).update("UPDATE users SET photo = NULL WHERE id = 2");
        context.setVariable("limit", "0");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT id, name, password, photo FROM users WHERE id > ${limit} ORDER BY id")
                .extract("PASSWORD", "password")
                .extract("ID", "ids").build());

        assertThat(details(0)).containsExactly(
                "statement=SELECT id, name, password, photo FROM users WHERE id > 0 ORDER BY id",
                "rowCount=2",
                "rows.1={ \"ID\": 1, \"NAME\": \"joe\", \"PASSWORD\": \"****\", \"PHOTO\": \"2 bytes\" }",
                "rows.2={ \"ID\": 2, \"NAME\": \"say \\\"hi\\\", a=b\", \"PASSWORD\": \"****\", \"PHOTO\": null }",
                "variables.password=****",
                "variables.ids=1;2");
        assertThat(context.getVariable("password")).isEqualTo("topsecret;NULL");
    }

    @Test
    void reportsEachQueryOfOneAction() {
        insert(1, "joe", "x");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT id FROM users")
                .statement("SELECT name FROM users WHERE id = 5")
                .statement("SELECT nothing FROM nowhere").build());

        assertThat(details(0)).hasSize(7).startsWith(
                "statement.1=SELECT id FROM users",
                "statement.1.rowCount=1",
                "statement.1.rows.1={ \"ID\": 1 }",
                "statement.2=SELECT name FROM users WHERE id = 5",
                "statement.2.rowCount=0",
                "statement.3=SELECT nothing FROM nowhere");
    }

    @Test
    void limitsRows() {
        for (int id = 1; id <= 25; id++) {
            insert(id, "user" + id, "topsecret");
        }

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT id FROM users ORDER BY id").build());

        assertThat(details(0)).hasSize(23)
                .startsWith("statement=SELECT id FROM users ORDER BY id", "rowCount=25", "rows.1={ \"ID\": 1 }")
                .endsWith("rows.20={ \"ID\": 20 }", "rows.omitted=5");
    }

    @Test
    void limitsStatementsButKeepsFailedOnes() {
        ExecuteSQLAction.Builder builder = new ExecuteSQLAction.Builder().dataSource(dataSource);
        for (int id = 1; id <= 25; id++) {
            builder.statement("INSERT INTO users (id) VALUES (" + id + ")");
        }

        run(builder.statement("INSERT INTO nowhere VALUES (1)").build());

        assertThat(details(0)).hasSize(23)
                .contains("statement.20=INSERT INTO users (id) VALUES (20)", "statements.omitted=5", "statement.26=INSERT INTO nowhere VALUES (1)")
                .doesNotContain("statement.21=INSERT INTO users (id) VALUES (21)");
        assertThat(details(0).get(22)).startsWith("statement.26.error=");
    }

    @Test
    void cutsOffLongRowsAfterMasking() {
        insert(1, "x".repeat(2020), "topsecret");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT name, password FROM users").build());

        assertThat(details(0).get(2)).startsWith("rows.1={ \"NAME\": \"xxx").endsWith("... (truncated)").doesNotContain("tops");
    }

    @Test
    void leavesOutRowsWhenDisabled() {
        insert(1, "joe", "topsecret");
        System.setProperty(ROWS_PROPERTY, "false");
        try {
            run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource).statement("SELECT * FROM users").build());
        } finally {
            System.clearProperty(ROWS_PROPERTY);
        }

        assertThat(details(0)).containsExactly("statement=SELECT * FROM users", "rowCount=1");
    }

    @Test
    void reportsRowsWhenValidationFails() {
        insert(1, "joe", "topsecret");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT name FROM users").validate("NAME", "ann").build());

        assertThat(action(0).get("status")).isEqualTo("FAILURE");
        assertThat(details(0)).containsExactly("statement=SELECT name FROM users", "rowCount=1", "rows.1={ \"NAME\": \"joe\" }");
    }

    @Test
    void reportsFailedStatement() {
        run(new ExecuteSQLAction.Builder().dataSource(dataSource)
                .statement("INSERT INTO users (id) VALUES (1)")
                .statement("INSERT INTO nowhere VALUES (1)")
                .statement("INSERT INTO users (id) VALUES (2)").build());

        assertThat(action(0).get("status")).isEqualTo("FAILURE");
        assertThat(details(0)).hasSize(3).startsWith(
                "statement.1=INSERT INTO users (id) VALUES (1)", "statement.2=INSERT INTO nowhere VALUES (1)");
        assertThat(details(0).get(2)).startsWith("statement.2.error=").contains("NOWHERE");
    }

    @Test
    void reportsIgnoredErrors() {
        run(new ExecuteSQLAction.Builder().dataSource(dataSource).ignoreErrors(true)
                .statement("INSERT INTO nowhere VALUES (1)").build(),
            new ExecutePLSQLAction.Builder().dataSource(dataSource).ignoreErrors(true)
                .sqlScript("BROKEN BLOCK\n/\nUPDATE users SET name = 'x'\n/").build());

        assertThat(action(0).get("status")).isEqualTo("SUCCESS");
        assertThat(details(0)).hasSize(2);
        assertThat(details(0).get(1)).startsWith("error=").contains("NOWHERE");
        assertThat(action(1).get("status")).isEqualTo("SUCCESS");
        assertThat(details(1)).hasSize(3).startsWith("statement.1=BROKEN BLOCK").endsWith("statement.2=UPDATE users SET name = 'x'");
        assertThat(details(1).get(1)).startsWith("statement.1.error=").contains("BROKEN");
    }

    @Test
    void reportsNullStatementWithoutRepeatingPreviousStatement() {
        run(new ExecuteSQLAction.Builder().dataSource(dataSource).ignoreErrors(true)
                .statement("INSERT INTO users (id) VALUES (1)")
                .statement((String) null).build());

        assertThat(action(0).get("status")).isEqualTo("SUCCESS");
        assertThat(details(0)).hasSize(2)
                .startsWith("statement.1=INSERT INTO users (id) VALUES (1)")
                .doesNotContain("statement.2=INSERT INTO users (id) VALUES (1)");
        assertThat(details(0).get(1)).startsWith("statement.2.error=");
    }

    @Test
    void reportsStatementThatCannotBeResolved() {
        run(new ExecuteSQLAction.Builder().dataSource(dataSource)
                .statement("DELETE FROM users WHERE id = ${unknown}").build());
        assertThat(details(0)).hasSize(2).startsWith("statement=DELETE FROM users WHERE id = ${unknown}");
        assertThat(details(0).get(1)).startsWith("error=").contains("unknown");
    }

    @Test
    void reportsScriptThatCannotBeResolved() {
        run(new ExecutePLSQLAction.Builder().dataSource(dataSource).sqlScript("BEGIN ${unknown} END\n/").build());

        assertThat(action(0).get("status")).isEqualTo("FAILURE");
        assertThat(details(0)).hasSize(2).startsWith("statement=BEGIN ${unknown} END\n/");
        assertThat(details(0).get(1)).startsWith("error=").contains("unknown");
    }

    @Test
    void reportsStatementThatIsNoQuery() {
        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource).statement("DELETE FROM users").build());

        assertThat(action(0).get("status")).isEqualTo("FAILURE");
        assertThat(details(0)).hasSize(2).startsWith("statement=DELETE FROM users");
        assertThat(details(0).get(1)).startsWith("error=Missing SELECT");
    }

    @Test
    void reportsBlocksInTransaction() {
        context.setVariable("name", "joe");

        run(new ExecutePLSQLAction.Builder().dataSource(dataSource)
                .transactionManager(new DataSourceTransactionManager(dataSource))
                .sqlScript("INSERT INTO users (id, name) VALUES (1, '${name}')\n/").build(),
            new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .transactionManager(new DataSourceTransactionManager(dataSource))
                .statement("SELECT name FROM users").build());

        assertThat(details(0)).containsExactly("statement=INSERT INTO users (id, name) VALUES (1, 'joe')");
        assertThat(details(1)).contains("rows.1={ \"NAME\": \"joe\" }");
    }

    @Test
    void masksVariableFromSecretColumn() {
        insert(1, "joe", "topsecret");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT name, password FROM users")
                .extract("NAME", "user").extract("password", "credential").build(),
            new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT id FROM users WHERE name = '${credential}'").build());

        assertThat(details(0)).contains("variables.user=joe", "variables.credential=****");
        assertThat(details(1)).contains("statement=SELECT id FROM users WHERE name = '****'");
        assertThat(context.getVariable("credential")).isEqualTo("topsecret");
    }

    @Test
    void masksExtractedVariablesWhenRowsAreDisabled() {
        insert(1, "joe", "topsecret");
        System.setProperty(ROWS_PROPERTY, "false");
        try {
            run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                    .statement("SELECT name FROM users").extract("NAME", "user").build());
        } finally {
            System.clearProperty(ROWS_PROPERTY);
        }

        assertThat(details(0)).containsExactly("statement=SELECT name FROM users", "rowCount=1", "variables.user=****");
        assertThat(context.getVariable("user")).isEqualTo("joe");
    }

    @Test
    void replacesKnownSecretsInRowsThatStayValidJson() {
        insert(123456, "say pa\"ss12", "x");
        context.setVariable("globalPassword", "pa\"ss12");
        test.setVariableDefinitions(Map.of("pinSecret", 123456));

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource).statement("SELECT id, name FROM users").build());

        assertThat(details(0)).contains("rows.1={ \"ID\": \"****\", \"NAME\": \"say ****\" }");
    }

    @Test
    void replacesSecretsThatTheSameActionExtracts() {
        insert(123456, "pa\"ss12", "x");
        insert(5, "ann 123456", "x");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT id, name FROM users WHERE id > 5")
                .statement("SELECT id, name AS other FROM users ORDER BY id")
                .extract("NAME", "dbPassword").build(),
            new ExecuteSQLQueryAction.Builder().dataSource(dataSource)
                .statement("SELECT id FROM users WHERE id > 5").extract("ID", "pinSecret").build());

        assertThat(details(0)).containsExactly(
                "statement.1=SELECT id, name FROM users WHERE id > 5",
                "statement.1.rowCount=1",
                "statement.1.rows.1={ \"ID\": 123456, \"NAME\": \"****\" }",
                "statement.2=SELECT id, name AS other FROM users ORDER BY id",
                "statement.2.rowCount=2",
                "statement.2.rows.1={ \"ID\": 5, \"OTHER\": \"ann 123456\" }",
                "statement.2.rows.2={ \"ID\": 123456, \"OTHER\": \"****\" }",
                "variables.dbPassword=****");
        assertThat(details(1)).contains("rows.1={ \"ID\": \"****\" }", "variables.pinSecret=****");
    }

    @Test
    void replacesSecretsThatValidatorSets() {
        insert(123456, "joe", "x");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource).statement("SELECT id, name FROM users")
                .validator((rows, testContext) -> testContext.setVariable("pinSecret", rows.get(0).get("ID"))).build());

        assertThat(details(0)).contains("rows.1={ \"ID\": \"****\", \"NAME\": \"joe\" }", "variables.pinSecret=****");
    }

    @Test
    void reportsRowsThatTheDatabaseReturned() {
        insert(1, "joe", "x");

        run(new ExecuteSQLQueryAction.Builder().dataSource(dataSource).statement("SELECT name FROM users")
                .validator((rows, testContext) -> rows.get(0).put("NAME", "changed")).build());

        assertThat(details(0)).contains("rows.1={ \"NAME\": \"joe\" }");
    }

    private void insert(int id, String name, String password) {
        new JdbcTemplate(dataSource).update("INSERT INTO users VALUES (?, ?, ?, ?)", id, name, password, new byte[] { 1, 2 });
    }

    private void run(TestAction... actions) {
        for (TestAction action : actions) {
            test.addTestAction(action);
        }
        try {
            test.execute(context);
            test.finish(context);
        } catch (TestCaseFailedException ignored) {
            // the report is asserted by the tests
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> action(int index) {
        List<Map<String, Object>> tests = new Yaml().load(reporter.getJsonReport());
        return ((List<Map<String, Object>>) tests.get(0).get("actions")).get(index);
    }

    @SuppressWarnings("unchecked")
    private List<String> details(int index) {
        List<String> details = new ArrayList<>();
        for (Map<String, String> detail : (List<Map<String, String>>) action(index).getOrDefault("details", List.of())) {
            details.add(detail.get("name") + "=" + detail.get("value"));
        }
        return details;
    }
}
