package com.supplytrace;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SprintZeroSchemaTests {
    @Autowired JdbcTemplate jdbc;
    @Test void migratesAllSixtyFiveCoreTablesOnFreshPostgres() {
        assertThat(jdbc.queryForObject("select count(*) from information_schema.tables where table_schema='public' and table_type='BASE TABLE' and table_name <> 'flyway_schema_history'", Integer.class)).isEqualTo(65);
    }
    @Test void seedsPermissionsBundlesUnitsAndHistoricalBoundaryDataset() {
        assertThat(jdbc.queryForObject("select count(*) from permission_bundles", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from permissions", Integer.class)).isEqualTo(36);
        assertThat(jdbc.queryForObject("select count(*) from units", Integer.class)).isEqualTo(6);
        assertThat(jdbc.queryForObject("select count(*) from administrative_areas", Integer.class)).isEqualTo(63);
    }
}
