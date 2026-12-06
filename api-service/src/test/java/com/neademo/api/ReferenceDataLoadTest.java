package com.neademo.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.neademo.api.dataload.ReferenceDataLoader;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Checks the tables Hibernate creates from the entities, and loading reference data into them. */
class ReferenceDataLoadTest extends MySqlTest {

    @Autowired
    ReferenceDataLoader loader;

    @Autowired
    JdbcClient jdbc;

    @TempDir
    Path dir;

    @BeforeEach
    void writeFiles() throws Exception {
        Files.writeString(dir.resolve("farms.csv"), """
                farm_id,farm_name,latitude,longitude
                FARM01,Prairie Ridge,41.25,-96.53
                FARM02,High Plains,39.75,-101.22
                """);
        Files.writeString(dir.resolve("turbines.csv"), """
                turbine_id,farm_id,farm_name,latitude,longitude,rated_power_kw
                TURB001,FARM01,Prairie Ridge,41.263,-96.518,3500
                TURB002,FARM02,High Plains,39.741,-101.207,3360
                TURB003,FARM01,Prairie Ridge,41.221,-96.556,3500
                """);
    }

    @Test
    void everyTableIsCreatedFromTheEntities() {
        List<String> tables = jdbc.sql("SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()")
                .query(String.class).list();
        assertThat(tables).contains("farm", "turbine", "reading", "turbine_latest", "turbine_hourly",
                "turbine_daily", "farm_hourly", "farm_daily", "anomaly", "import_file");
    }

    /**
     * The design depends on readings being stored turbine-first (see docs/data_model.md).
     * Hibernate chooses the column order of a generated key, so this guards against it changing.
     */
    @Test
    void readingsAndRollupsAreKeyedTurbineFirstThenTime() {
        assertThat(primaryKeyColumns("reading")).containsExactly("turbine_id", "ts");
        assertThat(primaryKeyColumns("turbine_hourly")).containsExactly("turbine_id", "bucket_start");
        assertThat(primaryKeyColumns("turbine_daily")).containsExactly("turbine_id", "bucket_start");
        assertThat(primaryKeyColumns("farm_hourly")).containsExactly("farm_id", "bucket_start");
        assertThat(primaryKeyColumns("farm_daily")).containsExactly("farm_id", "bucket_start");
    }

    private List<String> primaryKeyColumns(String table) {
        return jdbc.sql("""
                SELECT column_name FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = ? AND constraint_name = 'PRIMARY'
                ORDER BY ordinal_position
                """).param(table).query(String.class).list();
    }

    @Test
    void loadsFarmsAndTurbinesAndLinksThem() {
        loader.load(dir);

        assertThat(count("farm")).isEqualTo(2);
        assertThat(count("turbine")).isEqualTo(3);
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM turbine t JOIN farm f ON f.id = t.farm_id
                WHERE f.code = 'FARM01' AND t.rated_power_kw = 3500
                """).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void loadingTwiceUpdatesInsteadOfDuplicating() throws Exception {
        loader.load(dir);
        Files.writeString(dir.resolve("turbines.csv"), """
                turbine_id,farm_id,farm_name,latitude,longitude,rated_power_kw
                TURB001,FARM01,Prairie Ridge,41.263,-96.518,4200
                TURB002,FARM02,High Plains,39.741,-101.207,3360
                TURB003,FARM01,Prairie Ridge,41.221,-96.556,3500
                """);
        loader.load(dir);

        assertThat(count("turbine")).isEqualTo(3);
        assertThat(jdbc.sql("SELECT rated_power_kw FROM turbine WHERE code = 'TURB001'")
                .query(Double.class).single()).isEqualTo(4200.0);
    }

    @Test
    void rejectsATurbineFileWithoutRatedPower() throws Exception {
        Files.writeString(dir.resolve("turbines.csv"), """
                turbine_id,farm_id,farm_name,latitude,longitude
                TURB001,FARM01,Prairie Ridge,41.263,-96.518
                """);

        assertThatThrownBy(() -> loader.load(dir)).hasMessageContaining("rated_power_kw");
    }

    @Test
    void rejectsATurbineWhoseFarmIsUnknown() throws Exception {
        Files.writeString(dir.resolve("turbines.csv"), """
                turbine_id,farm_id,farm_name,latitude,longitude,rated_power_kw
                TURB900,FARM99,Nowhere,41.263,-96.518,3500
                """);

        assertThatThrownBy(() -> loader.load(dir)).hasMessageContaining("FARM99");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM turbine WHERE code = 'TURB900'").query(Integer.class).single()).isZero();
    }

    private int count(String table) {
        return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
    }
}
