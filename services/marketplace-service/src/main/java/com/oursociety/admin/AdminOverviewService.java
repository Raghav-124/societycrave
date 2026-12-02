package com.oursociety.admin;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;

/** Computes database-side operational totals without loading Marketplace tables into the web tier. */
@Service
public class AdminOverviewService {
    private final JdbcTemplate jdbc;

    public AdminOverviewService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Overview load(AdminDateWindow window) {
        String ordersRange = window.allTime() ? "" : " and created_at >= ? and created_at < ?";
        Object[] rangeArgs = window.allTime() ? new Object[0] : new Object[]{Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive())};
        long chefs = count("select count(*) from societycrave_chefs");
        long totalListings = count("select count(*) from societycrave_listings");
        long activeListings = count("select count(*) from societycrave_listings where status='ACTIVE'");
        long availableListings = count("select count(*) from societycrave_listings where status='ACTIVE' and inventory_quantity > reserved_quantity + fulfilled_quantity");
        long orders = count("select count(*) from societycrave_orders where 1=1" + ordersRange, rangeArgs);
        long grossOrderValuePaise = sum("select coalesce(sum(quantity * unit_price_paise),0) from societycrave_orders where 1=1" + ordersRange, rangeArgs);
        long collectedOnlinePaise = sum("select coalesce(sum(amount_paise),0) from societycrave_payments where provider='RAZORPAY' and status='CAPTURED' and signature_verified=true" +
            periodClause("created_at", window), rangeArgs);
        long collectedCashPaise = sum("select coalesce(sum(amount_paise),0) from societycrave_payments where provider='CASH' and status='COLLECTED'" +
            periodClause("created_at", window), rangeArgs);
        long processedRefundPaise = sum("select coalesce(sum(amount_paise),0) from societycrave_refunds where status='PROCESSED'" +
            periodClause("created_at", window), rangeArgs);
        long pendingRefundPaise = sum("select coalesce(sum(amount_paise),0) from societycrave_refunds where status in ('REQUESTED','PENDING','SUBMISSION_UNKNOWN')" +
            periodClause("created_at", window), rangeArgs);
        long pendingRefunds = count("select count(*) from societycrave_refunds where status in ('REQUESTED','PENDING','SUBMISSION_UNKNOWN')" +
            periodClause("created_at", window), rangeArgs);
        long openComplaints = count("select count(*) from societycrave_complaints where status='OPEN'" + periodClause("created_at", window), rangeArgs);
        long inReviewComplaints = count("select count(*) from societycrave_complaints where status='IN_PROGRESS'" + periodClause("created_at", window), rangeArgs);
        long completedOrders = count("select count(*) from societycrave_orders where status='FULFILLED'" + ordersRange, rangeArgs);
        long cancelledOrders = count("select count(*) from societycrave_orders where status='CANCELLED'" + ordersRange, rangeArgs);
        long pendingSettlementsPaise = pendingSettlements();
        return new Overview(chefs, totalListings, activeListings, availableListings, orders, completedOrders, cancelledOrders,
            grossOrderValuePaise, collectedOnlinePaise, collectedCashPaise, processedRefundPaise,
            pendingRefunds, pendingRefundPaise, openComplaints, inReviewComplaints, pendingSettlementsPaise,
            orderStatus(window), paymentProviders(window), complaintStatuses(window), orderTrend(window),
            categoryOrders(window), topChefs(window), "UTC");
    }

    private String periodClause(String column, AdminDateWindow window) {
        return window.allTime() ? "" : " and " + column + " >= ? and " + column + " < ?";
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private long sum(String sql, Object... args) { return count(sql, args); }

    private long pendingSettlements() {
        String sql = """
            select coalesce(sum(case
              when o.status='FULFILLED' and o.payment_status in ('PAID','COLLECTED')
                then o.quantity * o.unit_price_paise
              when o.status='CANCELLED' and o.payment_method='RAZORPAY' and o.payment_status='PAID'
                and o.cancellation_policy_version is not null and o.cancellation_waived_at is null
                and coalesce((select sum(r.amount_paise) from societycrave_refunds r where r.order_id=o.id and r.status='PROCESSED'),0)
                    >= coalesce(o.cancellation_refund_paise,0)
                and not exists (select 1 from societycrave_refunds r where r.order_id=o.id and r.status in ('REQUESTED','PENDING','SUBMISSION_UNKNOWN'))
                then greatest(o.quantity * o.unit_price_paise - coalesce((select sum(r.amount_paise) from societycrave_refunds r where r.order_id=o.id and r.status='PROCESSED'),0),0)
              else 0 end),0)
            from societycrave_orders o left join societycrave_chef_settlements s on s.order_id=o.id
            where s.id is null
            """;
        return sum(sql);
    }

    private List<CountPoint> orderStatus(AdminDateWindow window) {
        String sql = "select status, count(*) from societycrave_orders where 1=1" + periodClause("created_at", window) + " group by status order by status";
        return window.allTime() ? jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)))
            : jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)), Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive()));
    }

    private List<CountPoint> paymentProviders(AdminDateWindow window) {
        String sql = "select concat(provider, ':', status), count(*) from societycrave_payments where 1=1" + periodClause("created_at", window) + " group by provider,status order by provider,status";
        return window.allTime() ? jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)))
            : jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)), Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive()));
    }

    private List<CountPoint> complaintStatuses(AdminDateWindow window) {
        String sql = "select status, count(*) from societycrave_complaints where 1=1" + periodClause("created_at", window) + " group by status order by status";
        return window.allTime() ? jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)))
            : jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)), Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive()));
    }

    private List<TrendPoint> orderTrend(AdminDateWindow window) {
        return jdbc.query("select date(created_at), count(*) from societycrave_orders where created_at >= ? and created_at < current_timestamp " +
                "group by date(created_at) order by date(created_at) limit 400",
            (rs, row) -> new TrendPoint(rs.getDate(1).toLocalDate(), rs.getLong(2)), Timestamp.from(window.trendFrom()));
    }

    private List<CountPoint> categoryOrders(AdminDateWindow window) {
        String sql = "select l.food_category, sum(o.quantity) from societycrave_orders o " +
            "join societycrave_listings l on l.id=o.listing_id where o.status <> 'CANCELLED'" +
            periodClause("o.created_at", window) + " group by l.food_category order by sum(o.quantity) desc limit 8";
        return window.allTime() ? jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)))
            : jdbc.query(sql, (rs, row) -> new CountPoint(rs.getString(1), rs.getLong(2)), Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive()));
    }

    private List<TopChef> topChefs(AdminDateWindow window) {
        String sql = "select o.chef_display_name_snapshot, count(*) from societycrave_orders o where o.status='FULFILLED'" +
            periodClause("o.created_at", window) + " group by o.chef_display_name_snapshot order by count(*) desc limit 10";
        return window.allTime() ? jdbc.query(sql, (rs, row) -> new TopChef(rs.getString(1), rs.getLong(2)))
            : jdbc.query(sql, (rs, row) -> new TopChef(rs.getString(1), rs.getLong(2)), Timestamp.from(window.fromInclusive()), Timestamp.from(window.toExclusive()));
    }

    public record CountPoint(String label, long count) {}
    public record TrendPoint(LocalDate date, long count) {}
    public record TopChef(String chefName, long completedOrders) {}
    public record Overview(long chefs, long totalListings, long activeListings, long availableListings, long orders,
                           long completedOrders, long cancelledOrders, long grossOrderValuePaise,
                           long collectedOnlinePaise, long collectedCashPaise, long processedRefundPaise,
                           long pendingRefunds, long pendingRefundPaise, long openComplaints, long inReviewComplaints,
                           long eligiblePendingSettlementsPaise, List<CountPoint> orderStatuses,
                           List<CountPoint> paymentProviders, List<CountPoint> complaintStatuses,
                           List<TrendPoint> orderTrend, List<CountPoint> categoryOrders,
                           List<TopChef> topChefs, String timezone) {}
}
