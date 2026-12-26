package com.example.commerce.adapter.out.jdbc.config.datasource;

import java.util.Map;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 변경 트랜잭션이면 writer, 읽기 전용 트랜잭션이거나 트랜잭션이 없으면 reader를 고른다. */
class RoutingDataSource extends AbstractRoutingDataSource {
    RoutingDataSource(DataSource writer, DataSource reader) {
        setTargetDataSources(Map.of(DatabaseType.WRITER, writer, DatabaseType.READER, reader));
        setDefaultTargetDataSource(reader);
        afterPropertiesSet();
    }

    @Override
    protected DatabaseType determineCurrentLookupKey() {
        var writes = TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly();

        return writes ? DatabaseType.WRITER : DatabaseType.READER;
    }

    private enum DatabaseType {
        /** 변경할 수 있는 DB */
        WRITER,
        /** 읽기만 하는 DB */
        READER
    }
}
