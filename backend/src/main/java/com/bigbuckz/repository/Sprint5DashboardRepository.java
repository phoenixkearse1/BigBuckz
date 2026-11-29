package com.bigbuckz.repository;
import java.time.LocalDate;
import java.sql.Types;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
@Repository
public class Sprint5DashboardRepository {
    private final JdbcTemplate jdbc;
    public Sprint5DashboardRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public String summary(long userId, LocalDate from, LocalDate to) {
        return jdbc.query(con -> {
            var ps = con.prepareStatement("SELECT public.bb_s5_dashboard_summary(?, ?, ?)::text");
            ps.setLong(1, userId);
            if (from == null) ps.setNull(2, Types.DATE); else ps.setObject(2, from);
            if (to == null) ps.setNull(3, Types.DATE); else ps.setObject(3, to);
            return ps;
        }, rs -> {
            if (!rs.next()) throw new IllegalStateException("Dashboard returned no result");
            String json = rs.getString(1);
            if (json == null) throw new IllegalStateException("Dashboard returned null");
            return json;
        });
    }
}
