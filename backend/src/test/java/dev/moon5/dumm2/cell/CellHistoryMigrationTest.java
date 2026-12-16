package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class CellHistoryMigrationTest {
    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19-alpine");

    @Test
    void upgradesPartialAndLoadedCellsWithoutChangingIdentityMaterialsOrTimes() {
        var dataSource =
                new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        var jdbc = new JdbcTemplate(dataSource);
        // 최신 R__ 시드는 V7의 tray를 사용한다. 이전 버전은 당시 필요한 기준정보만 직접 준비한다.
        var migrations = Flyway.configure().dataSource(dataSource).repeatableSqlMigrationPrefix("Fixture");
        migrations.target("5").load().migrate();
        jdbc.update("INSERT INTO product (code, name) VALUES ('D2-P60', '셀')");
        jdbc.update("INSERT INTO stacker (code) VALUES ('STK-01'), ('STK-02')");
        jdbc.update("INSERT INTO tray_slot (tray_code, slot_no) VALUES ('TRAY-02', 7)");

        jdbc.update("""
                INSERT INTO production_order(order_no, product_code, quantity, due_date, received_at)
                VALUES ('PO-OLD', 'D2-P60', 10, '2027-01-01', now())
                """);
        jdbc.update("""
                INSERT INTO assembled_cell(order_no, request_id, stacker_code, cathode_lot, anode_lot,
                    separator_lot, assembled_at, pouch_film_lot, packaged_at, electrolyte_lot, sealed_at)
                VALUES
                ('PO-OLD', gen_random_uuid(), 'STK-01', 'P1', 'N1', 'S1', '2026-12-01 10:00+09',
                    NULL, NULL, NULL, NULL),
                ('PO-OLD', gen_random_uuid(), 'STK-02', 'P2', 'N2', 'S2', '2026-12-01 11:00+09',
                    'F2', '2026-12-01 11:02+09', NULL, NULL),
                ('PO-OLD', gen_random_uuid(), 'STK-01', 'P3', 'N3', 'S3', '2026-12-01 12:00:00.123456+09',
                    'F3', '2026-12-01 12:02+09', 'EL3', '2026-12-01 12:03+09')
                """);
        jdbc.update("""
                UPDATE tray_slot SET cell_id = 3, loaded_at = '2026-12-01 12:04+09'
                WHERE tray_code = 'TRAY-02' AND slot_no = 7
                """);
        var before = jdbc.queryForList("""
                SELECT c.id, c.order_no, c.request_id, c.stacker_code, c.cathode_lot, c.anode_lot, c.separator_lot,
                    c.assembled_at, c.pouch_film_lot, c.packaged_at, c.electrolyte_lot, c.sealed_at,
                    t.tray_code, t.slot_no, t.loaded_at
                FROM assembled_cell c LEFT JOIN tray_slot t ON t.cell_id = c.id ORDER BY c.id
                """);

        var flyway = migrations.target("6").load();
        flyway.migrate();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        var after = jdbc.queryForList("""
                SELECT c.id, c.order_no, c.request_id, s.stacker_code, s.cathode_lot, s.anode_lot, s.separator_lot,
                    h1.completed_at AS assembled_at, p.pouch_film_lot, h2.completed_at AS packaged_at,
                    e.electrolyte_lot, h3.completed_at AS sealed_at, t.tray_code, t.slot_no, t.loaded_at
                FROM cell c
                JOIN cell_process_history h1 ON h1.cell_id = c.id AND h1.process_code = 'STACKING'
                JOIN stacking_result s ON s.history_id = h1.id
                LEFT JOIN cell_process_history h2 ON h2.cell_id = c.id AND h2.process_code = 'PACKAGING'
                LEFT JOIN packaging_result p ON p.history_id = h2.id
                LEFT JOIN cell_process_history h3 ON h3.cell_id = c.id AND h3.process_code = 'SEALING'
                LEFT JOIN sealing_result e ON e.history_id = h3.id
                LEFT JOIN tray_slot t ON t.cell_id = c.id ORDER BY c.id
                """);
        assertThat(after).isEqualTo(before);
        assertThat(jdbc.queryForList(
                        "SELECT count(*) FROM cell_process_history GROUP BY cell_id ORDER BY cell_id", Long.class))
                .containsExactly(1L, 2L, 3L);
        assertThat(jdbc.queryForObject(
                        "INSERT INTO cell (order_no, request_id) VALUES ('PO-OLD', gen_random_uuid()) RETURNING id",
                        Long.class))
                .isEqualTo(4L);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO cell_process_history(cell_id, process_code, completed_at) VALUES (1, 'SEALING', now())
                """)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO packaging_result(history_id, pouch_film_lot)
                SELECT id, 'F1' FROM cell_process_history WHERE cell_id = 1 AND process_code = 'STACKING'
                """)).isInstanceOf(DataIntegrityViolationException.class);
        Flyway.configure().dataSource(dataSource).target("7").load().migrate();
        assertThat(jdbc.queryForObject("""
                SELECT s.cell_id FROM tray_slot s JOIN tray t ON t.code = s.tray_code
                WHERE t.code = 'TRAY-02' AND s.slot_no = 7
                """, Long.class)).isEqualTo(3L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tray_slot", Integer.class))
                .isEqualTo(48);
    }
}
