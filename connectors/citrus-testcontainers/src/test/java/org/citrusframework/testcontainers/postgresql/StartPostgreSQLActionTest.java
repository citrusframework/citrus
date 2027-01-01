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

package org.citrusframework.testcontainers.postgresql;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.JdbcDatabaseContainer.NoDriverFoundException;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StartPostgreSQLActionTest {

    private static final String CONTAINER_NAME = "my-postgresql";
    private static final String INIT_SCRIPT = "CREATE TABLE orders (id INTEGER)";

    private final PostgreSQLContainer container = mock(PostgreSQLContainer.class);
    private final TestContext context = new TestContext();

    @Test
    void namesTheMissingDriverWhenTheInitScriptCannotRun() throws SQLException {
        NoDriverFoundException noDriver = new NoDriverFoundException("Could not get Driver",
                new ClassNotFoundException("org.postgresql.Driver"));
        when(container.createConnection(anyString())).thenThrow(noDriver);
        StartPostgreSQLAction action = startAction();

        assertThatThrownBy(() -> action.doExecute(context))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessageContaining("PostgreSQL JDBC driver")
                .hasMessageContaining("# deps: org.postgresql:postgresql:<version>")
                .hasMessageContaining("--dep")
                .hasRootCause(noDriver.getCause());
    }

    @Test
    void keepsTheDatabaseErrorWhenAStatementFails() throws SQLException {
        SQLException databaseError = new SQLException("syntax error");
        Statement statement = mock(Statement.class);
        when(statement.execute(anyString())).thenThrow(databaseError);
        Connection connection = connection(statement);
        when(container.createConnection(anyString())).thenReturn(connection);
        StartPostgreSQLAction action = startAction();

        assertThatThrownBy(() -> action.doExecute(context))
                .hasRootCause(databaseError)
                .hasStackTraceContaining(INIT_SCRIPT);
    }

    @Test
    void runsTheInitScript() throws SQLException {
        Statement statement = mock(Statement.class);
        Connection connection = connection(statement);
        when(container.createConnection(anyString())).thenReturn(connection);

        startAction().doExecute(context);

        verify(statement).execute(INIT_SCRIPT);
    }

    private static Connection connection(Statement statement) throws SQLException {
        Connection connection = mock(Connection.class);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.getConnection()).thenReturn(connection);
        return connection;
    }

    private StartPostgreSQLAction startAction() {
        InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
        when(containerInfo.getName()).thenReturn("/" + CONTAINER_NAME);
        when(container.getContainerInfo()).thenReturn(containerInfo);
        when(container.getContainerName()).thenReturn("/" + CONTAINER_NAME);
        when(container.getDriverClassName()).thenReturn("org.postgresql.Driver");
        when(container.getJdbcUrl()).thenReturn("jdbc:postgresql://localhost:5432/test");

        SimpleReferenceResolver referenceResolver = new SimpleReferenceResolver();
        referenceResolver.bind(CONTAINER_NAME, container);
        context.setReferenceResolver(referenceResolver);

        return new StartPostgreSQLAction.Builder()
                .containerName(CONTAINER_NAME)
                .withReferenceResolver(referenceResolver)
                .initScript(INIT_SCRIPT)
                .autoRemove(false)
                .build();
    }
}
