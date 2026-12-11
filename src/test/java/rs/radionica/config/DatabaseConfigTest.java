package rs.radionica.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Types;
import java.util.Map;
import javax.sql.DataSource;
import javax.sql.rowset.RowSetMetaDataImpl;
import javax.sql.rowset.RowSetProvider;
import org.jdbi.v3.core.generic.GenericType;
import org.jdbi.v3.core.mapper.RowMappers;
import org.junit.jupiter.api.Test;
import rs.radionica.billing.repository.BillingRepository;
import rs.radionica.stock.StockRepository;

class DatabaseConfigTest {
    @Test
    void registersMapperForMapRowsUsedBySqlObjects() {
        var jdbi = new DatabaseConfig().jdbi(mock(DataSource.class));
        var mapType = new GenericType<Map<String, Object>>() {};
        assertTrue(jdbi.getConfig(RowMappers.class).findFor(mapType).isPresent());
    }

    @Test
    void sqlObjectReturnsOneRowAsMap() throws Exception {
        var dataSource = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(PreparedStatement.class);
        var row = RowSetProvider.newFactory().createCachedRowSet();
        var metadata = new RowSetMetaDataImpl();
        metadata.setColumnCount(1);
        metadata.setColumnName(1, "amount");
        metadata.setColumnLabel(1, "amount");
        metadata.setColumnType(1, Types.NUMERIC);
        row.setMetaData(metadata);
        row.moveToInsertRow();
        row.updateBigDecimal(1, new BigDecimal("12.50"));
        row.insertRow();
        row.moveToCurrentRow();
        row.beforeFirst();
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString(), anyInt(), anyInt())).thenReturn(statement);
        when(statement.execute()).thenReturn(true);
        when(statement.getResultSet()).thenReturn(row);
        var repository = new DatabaseConfig().jdbi(dataSource).onDemand(BillingRepository.class);
        assertEquals(new BigDecimal("12.50"), repository.reversedAmount(1).get("amount"));
    }

    @Test
    void nullableMovementKeyIsExplicitlyTypedAsUuid() throws Exception {
        var dataSource = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(PreparedStatement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString(), anyInt(), anyInt())).thenReturn(statement);
        when(statement.getUpdateCount()).thenReturn(1);
        var repository = new DatabaseConfig().jdbi(dataSource).onDemand(StockRepository.class);
        repository.movement(1, null, null, null, "ISSUE", -1, "test", "actor");
        verify(connection).prepareStatement(contains("cast(? AS uuid)"), anyInt(), anyInt());
    }
}
