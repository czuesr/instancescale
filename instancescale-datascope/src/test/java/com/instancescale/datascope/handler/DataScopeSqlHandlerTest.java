package com.instancescale.datascope.handler;

import com.instancescale.common.context.UserContext;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DataScopeSqlHandlerTest {

    private final DataScopeSqlHandler.DataScopeRule rule =
            new DataScopeSqlHandler.DataScopeRule("d", "u", "dept");

    @Test
    void starPermissionSkipsFilter() {
        UserContext user = UserContext.builder().permissions(Set.of("*")).build();
        assertThat(DataScopeSqlHandler.buildExpression(rule, user)).isNull();
    }

    @Test
    void emptyPermissionsDenyAll() {
        UserContext user = UserContext.builder().permissions(Set.of()).build();
        assertThat(DataScopeSqlHandler.buildExpression(rule, user).toString()).contains("= -1");
    }

    @Test
    void numericPermissionsBuildInClause() {
        UserContext user = UserContext.builder().permissions(Set.of("1", "2", "role")).build();
        String sql = DataScopeSqlHandler.buildExpression(rule, user).toString();
        assertThat(sql).contains("d.id").contains("1").contains("2");
    }

    @Test
    void nonNumericOnlyPermissionsDenyAll() {
        UserContext user = UserContext.builder().permissions(Set.of("role-admin")).build();
        assertThat(DataScopeSqlHandler.buildExpression(rule, user).toString()).contains("= -1");
    }
}
