package com.oursociety.admin;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/** Executes bounded aggregate queries in Identity's own database for Super Admin dashboards. */
@Service
public class AdminOverviewService {
    private final JdbcTemplate jdbc;

    public AdminOverviewService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Overview load(AdminDateWindow window) {
        long residents = count("select count(*) from societycrave_users");
        long memberships = count("select count(*) from societycrave_memberships where status='ACTIVE'");
        long societies = count("select count(*) from societycrave_societies where verification_status <> 'ADMIN_REJECTED'");
        long pendingSocieties = count("select count(*) from societycrave_societies where verification_status='MANUAL_SUBMITTED'");
        String range = window.allTime() ? "" : " where created_at >= ? and created_at < ?";
        Object[] params = window.allTime() ? new Object[0] : new Object[]{Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive())};
        long newResidents = count("select count(*) from societycrave_users" + range, params);
        long newMemberships = count("select count(*) from societycrave_memberships" + range, params);
        List<TrendPoint> residentTrend = trend("societycrave_users", window.trendFrom());
        List<TrendPoint> membershipTrend = trend("societycrave_memberships", window.trendFrom());
        return new Overview(residents, memberships, societies, pendingSocieties, newResidents,
            newMemberships, residentTrend, membershipTrend, "UTC");
    }

    private long count(String sql, Object... args) {
        Long result = jdbc.queryForObject(sql, Long.class, args);
        return result == null ? 0L : result;
    }

    private List<TrendPoint> trend(String table, java.time.Instant from) {
        // Table names are a closed internal allow-list; values remain bound parameters.
        if (!table.equals("societycrave_users") && !table.equals("societycrave_memberships")) throw new IllegalArgumentException("Unsupported trend table");
        return jdbc.query("select to_char(date_trunc('day', created_at at time zone 'UTC'), 'YYYY-MM-DD'), count(*) " +
                "from " + table + " where created_at >= ? group by 1 order by 1 limit 400",
            (rs, row) -> new TrendPoint(LocalDate.parse(rs.getString(1)), rs.getLong(2)), Timestamp.from(from));
    }

    public record TrendPoint(LocalDate date, long count) {}
    public record Overview(long registeredResidents, long activeMemberships, long societies,
                           long pendingSocietyModeration, long newResidents, long newMemberships,
                           List<TrendPoint> residentRegistrations, List<TrendPoint> membershipGrowth,
                           String timezone) {}
}
