package com.oursociety.admin;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/** Searches bounded Marketplace-owned results; security validates admin role and active session first. */
@RestController
@RequestMapping("/api/admin/marketplace/search")
public class AdminGlobalSearchController {
    private final JdbcTemplate jdbc;
    public AdminGlobalSearchController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public List<Result> search(@RequestParam String q) {
        String pattern = "%" + clean(q).toLowerCase(java.util.Locale.ROOT) + "%";
        List<Result> result = new ArrayList<>();
        add(result, "CHEF", "select id, display_name, society_id from societycrave_chefs where lower(display_name) like ? or lower(cuisine_specialties) like ? or lower(id) like ? limit 5",
            pattern, pattern, pattern, "/admin/chefs");
        add(result, "LISTING", "select id, title, concat(food_category, ' · ', status) from societycrave_listings where lower(title) like ? or lower(food_category) like ? or lower(id) like ? limit 5",
            pattern, pattern, pattern, "/admin/listings");
        add(result, "ORDER", "select id, listing_title_snapshot, concat(status, ' · ', payment_status) from societycrave_orders where lower(id) like ? or lower(listing_title_snapshot) like ? or lower(chef_display_name_snapshot) like ? limit 5",
            pattern, pattern, pattern, "/admin/orders");
        add(result, "PAYMENT", "select id, concat('Payment ', left(id, 8)), status from societycrave_payments where lower(id) like ? or lower(coalesce(provider_order_id,'')) like ? or lower(coalesce(provider_payment_id,'')) like ? limit 5",
            pattern, pattern, pattern, "/admin/payments");
        add(result, "REFUND", "select id, concat('Refund ', left(id, 8)), status from societycrave_refunds where lower(id) like ? or lower(coalesce(provider_refund_id,'')) like ? or lower(reason) like ? limit 5",
            pattern, pattern, pattern, "/admin/refunds");
        add(result, "COMPLAINT", "select id, reference, concat(category, ' · ', status) from societycrave_complaints where lower(id) like ? or lower(reference) like ? or lower(category) like ? limit 5",
            pattern, pattern, pattern, "/admin/complaints");
        return result.stream().limit(30).toList();
    }

    private void add(List<Result> target, String type, String sql, String first, String second, String third, String route) {
        jdbc.query(sql, (org.springframework.jdbc.core.RowCallbackHandler) rs ->
            target.add(new Result(type, rs.getString(1), rs.getString(2), rs.getString(3), route)), first, second, third);
    }

    private static String clean(String value) {
        if (value == null || value.trim().length() < 2 || value.trim().length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search must contain 2 to 100 characters");
        }
        return value.trim();
    }

    public record Result(String type, String id, String title, String detail, String route) {}
}
