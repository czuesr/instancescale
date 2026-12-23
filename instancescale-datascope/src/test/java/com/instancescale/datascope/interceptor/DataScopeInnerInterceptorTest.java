package com.instancescale.datascope.interceptor;

import com.instancescale.common.context.UserContext;
import com.instancescale.datascope.annotation.DataScope;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataScopeInnerInterceptorTest {

    @Test
    void appendsWhereWhenMissing() {
        MappedStatement ms = mock(MappedStatement.class);
        when(ms.getId()).thenReturn(SampleMapper.class.getName() + ".selectAll");
        when(ms.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);

        BoundSql boundSql = new BoundSql(new Configuration(), "SELECT * FROM orders", Collections.emptyList(), null);
        UserContext user = UserContext.builder().permissions(Set.of("10")).build();

        new DataScopeInnerInterceptor().applyDataScope(ms, boundSql, user);

        assertThat(boundSql.getSql()).contains("WHERE").contains("d.id");
    }

    @Test
    void appendsAndWhenWhereExists() {
        MappedStatement ms = mock(MappedStatement.class);
        when(ms.getId()).thenReturn(SampleMapper.class.getName() + ".selectAll");
        when(ms.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);

        BoundSql boundSql = new BoundSql(new Configuration(),
                "SELECT * FROM orders WHERE deleted = false", Collections.emptyList(), null);
        UserContext user = UserContext.builder().permissions(Set.of("10")).build();

        new DataScopeInnerInterceptor().applyDataScope(ms, boundSql, user);

        assertThat(boundSql.getSql()).contains("AND (").contains("d.id");
    }

    interface SampleMapper {
        @DataScope
        void selectAll();
    }
}
