package com.twa.userservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AdminDataService {
    private static final List<String> SIZES = List.of("XS", "S", "M", "L", "XL", "XXL");
    private static final List<String> ROLES = List.of("customer", "admin", "staff");
    private static final List<String> ADMIN_ROLES = List.of("super_admin", "catalog_manager", "fulfillment", "marketing");
    private static final List<String> ORDER_STATUSES = List.of(
        "pending", "confirmed", "processing", "shipped", "delivered", "cancelled", "returned"
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AdminDataService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> listProducts() {
        return listProducts("SELECT * FROM products ORDER BY updated_at DESC");
    }

    @Transactional
    public Map<String, Object> createProduct(Map<String, Object> input) {
        String slug = requiredText(input.get("slug"), "Slug", 160);
        String name = requiredText(input.get("name"), "Product name", 180);
        String description = requiredText(input.get("description"), "Description", 10000);
        String categoryId = requiredText(input.get("categoryId"), "Category", 36);
        BigDecimal basePrice = decimal(input.get("basePrice"), "Price");
        BigDecimal discount = decimal(input.getOrDefault("discountPercent", 0), "Discount");
        int deliveryDays = positiveInteger(input.getOrDefault("estimatedDeliveryDays", 5), "Delivery days");
        if (basePrice.signum() <= 0) throw badRequest("Price must be greater than zero.");
        if (discount.signum() < 0 || discount.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw badRequest("Discount must be between 0 and 100.");
        }
        List<Map<String, Object>> sizes = normalizeSizes(input.get("sizes"), slug);
        List<Map<String, Object>> images = normalizeImages(input.get("images"), name);
        String id = id();
        jdbc.update(
            """
                INSERT INTO products
                (id, slug, category_id, name, description, short_description, video_url, base_price,
                 discount_percent, estimated_delivery_days, is_active, tags, customization_options, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
            id, slug, categoryId, name, description, optionalText(input.get("shortDescription"), 512),
            optionalText(input.get("videoUrl"), 1024), basePrice, discount, deliveryDays,
            booleanValue(input.getOrDefault("isActive", true), "Active"),
            json(input.getOrDefault("tags", List.of())), json(input.getOrDefault("customizationOptions", List.of())),
            Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now())
        );
        replaceProductSizes(id, sizes);
        replaceProductImages(id, images);
        return requireProduct(id);
    }

    @Transactional
    public Map<String, Object> updateProduct(String id, Map<String, Object> input) {
        Map<String, Object> existing = one(
            "SELECT id, slug, name FROM products WHERE id = ?", id
        ).orElseThrow(() -> notFound("Product not found."));
        List<String> assignments = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        addIfPresent(input, "slug", "slug", value -> requiredText(value, "Slug", 160), assignments, values);
        addIfPresent(input, "name", "name", value -> requiredText(value, "Product name", 180), assignments, values);
        addIfPresent(input, "description", "description", value -> requiredText(value, "Description", 10000), assignments, values);
        addIfPresent(input, "shortDescription", "short_description", value -> optionalText(value, 512), assignments, values);
        addIfPresent(input, "videoUrl", "video_url", value -> optionalText(value, 1024), assignments, values);
        addIfPresent(input, "categoryId", "category_id", value -> requiredText(value, "Category", 36), assignments, values);
        addIfPresent(input, "basePrice", "base_price", value -> {
            BigDecimal price = decimal(value, "Price");
            if (price.signum() <= 0) throw badRequest("Price must be greater than zero.");
            return price;
        }, assignments, values);
        addIfPresent(input, "discountPercent", "discount_percent", value -> {
            BigDecimal discount = decimal(value, "Discount");
            if (discount.signum() < 0 || discount.compareTo(BigDecimal.valueOf(100)) > 0) {
                throw badRequest("Discount must be between 0 and 100.");
            }
            return discount;
        }, assignments, values);
        addIfPresent(input, "estimatedDeliveryDays", "estimated_delivery_days",
            value -> positiveInteger(value, "Delivery days"), assignments, values);
        addIfPresent(input, "isActive", "is_active",
            value -> booleanValue(value, "Active"), assignments, values);
        if (input.containsKey("tags")) add(assignments, values, "tags", json(input.get("tags")));
        if (input.containsKey("customizationOptions")) {
            add(assignments, values, "customization_options", json(input.get("customizationOptions")));
        }
        if (!assignments.isEmpty()) {
            assignments.add("updated_at = ?");
            values.add(Timestamp.valueOf(LocalDateTime.now()));
            values.add(id);
            jdbc.update("UPDATE products SET " + String.join(", ", assignments) + " WHERE id = ?", values.toArray());
        }
        if (input.containsKey("sizes")) {
            String slug = input.containsKey("slug") ? String.valueOf(input.get("slug")) : String.valueOf(value(existing, "slug"));
            replaceProductSizes(id, normalizeSizes(input.get("sizes"), slug));
        }
        if (input.containsKey("images")) {
            String name = input.containsKey("name") ? String.valueOf(input.get("name")) : String.valueOf(value(existing, "name"));
            replaceProductImages(id, normalizeImages(input.get("images"), name));
        }
        return requireProduct(id);
    }

    public void deleteProduct(String id) {
        if (jdbc.update("DELETE FROM products WHERE id = ?", id) == 0) throw notFound("Product not found.");
    }

    public List<Map<String, Object>> listCustomers() {
        return jdbc.queryForList(
            """
                SELECT id, name, email, phone, role, admin_role AS adminRole,
                       is_blocked AS isBlocked, created_at AS createdAt
                FROM users ORDER BY created_at DESC
                """
        ).stream().map(row -> map(
            "id", value(row, "id"), "name", value(row, "name"), "email", value(row, "email"),
            "phone", value(row, "phone"), "role", value(row, "role"), "adminRole", value(row, "adminRole"),
            "isBlocked", booleanValue(value(row, "isBlocked")), "createdAt", timestamp(value(row, "createdAt"))
        )).toList();
    }

    public Map<String, Object> createCustomer(Map<String, Object> input) {
        String name = requiredText(input.get("name"), "Name", 120);
        String email = email(input.get("email"));
        String password = requiredText(input.get("password"), "Password", 255);
        if (password.length() < 8) throw badRequest("Password must be at least 8 characters.");
        String role = enumValue(input.getOrDefault("role", "customer"), ROLES, "Role");
        String adminRole = role.equals("customer") ? null
            : enumValue(input.getOrDefault("adminRole", "catalog_manager"), ADMIN_ROLES, "Admin permission");
        String id = id();
        jdbc.update(
            """
                INSERT INTO users (id, name, email, password_hash, phone, role, admin_role, is_blocked, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, FALSE, ?, ?)
                """,
            id, name, email, passwordEncoder.encode(password), optionalText(input.get("phone"), 32),
            role, adminRole, Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now())
        );
        return requireCustomer(id);
    }

    public Map<String, Object> updateCustomer(String id, Map<String, Object> input) {
        List<String> assignments = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        addIfPresent(input, "name", "name", value -> requiredText(value, "Name", 120), assignments, values);
        addIfPresent(input, "email", "email", value -> email(value), assignments, values);
        addIfPresent(input, "phone", "phone", value -> optionalText(value, 32), assignments, values);
        if (input.containsKey("role")) {
            String role = enumValue(input.get("role"), ROLES, "Role");
            add(assignments, values, "role", role);
            add(assignments, values, "admin_role", role.equals("customer") ? null
                : enumValue(input.getOrDefault("adminRole", "catalog_manager"), ADMIN_ROLES, "Admin permission"));
        } else if (input.containsKey("adminRole")) {
            add(assignments, values, "admin_role", enumValue(input.get("adminRole"), ADMIN_ROLES, "Admin permission"));
        }
        if (input.containsKey("isBlocked")) {
            add(assignments, values, "is_blocked", booleanValue(input.get("isBlocked"), "Blocked"));
        }
        if (assignments.isEmpty()) throw badRequest("No customer fields were supplied.");
        add(assignments, values, "updated_at", Timestamp.valueOf(LocalDateTime.now()));
        values.add(id);
        jdbc.update("UPDATE users SET " + String.join(", ", assignments) + " WHERE id = ?", values.toArray());
        return requireCustomer(id);
    }

    public void deleteCustomer(String id) {
        if (jdbc.update("DELETE FROM users WHERE id = ?", id) == 0) throw notFound("Customer not found.");
    }

    public List<Map<String, Object>> listBanners() {
        return jdbc.queryForList(
            """
                SELECT id, title, subtitle, type, media_url AS mediaUrl,
                       thumbnail_url AS thumbnailUrl, link_url AS linkUrl, sort_order AS sortOrder
                FROM banners ORDER BY sort_order, created_at DESC
                """
        ).stream().map(row -> map(
            "id", value(row, "id"), "title", value(row, "title"), "subtitle", value(row, "subtitle"),
            "type", value(row, "type"), "mediaUrl", value(row, "mediaUrl"),
            "thumbnailUrl", value(row, "thumbnailUrl"), "linkUrl", value(row, "linkUrl"),
            "sortOrder", number(value(row, "sortOrder"))
        )).toList();
    }

    public Map<String, Object> createBanner(Map<String, Object> input) {
        Map<String, Object> banner = normalizeBanner(input);
        String id = id();
        jdbc.update(
            """
                INSERT INTO banners (id, title, subtitle, type, media_url, thumbnail_url, link_url, sort_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
            id, value(banner, "title"), value(banner, "subtitle"), value(banner, "type"),
            value(banner, "mediaUrl"), value(banner, "thumbnailUrl"), value(banner, "linkUrl"),
            value(banner, "sortOrder")
        );
        return requireBanner(id);
    }

    public Map<String, Object> updateBanner(String id, Map<String, Object> input) {
        Map<String, Object> banner = normalizeBanner(input);
        int changed = jdbc.update(
            """
                UPDATE banners SET title = ?, subtitle = ?, type = ?, media_url = ?, thumbnail_url = ?,
                    link_url = ?, sort_order = ? WHERE id = ?
                """,
            value(banner, "title"), value(banner, "subtitle"), value(banner, "type"),
            value(banner, "mediaUrl"), value(banner, "thumbnailUrl"), value(banner, "linkUrl"),
            value(banner, "sortOrder"), id
        );
        if (changed == 0 && !exists("SELECT COUNT(*) FROM banners WHERE id = ?", id)) {
            throw notFound("Banner not found.");
        }
        return requireBanner(id);
    }

    public void deleteBanner(String id) {
        if (jdbc.update("DELETE FROM banners WHERE id = ?", id) == 0) throw notFound("Banner not found.");
    }

    public List<Map<String, Object>> listTestimonials() {
        return jdbc.queryForList(
            """
                SELECT id, customer_name AS customerName, location, rating, comment, avatar_url AS avatarUrl
                FROM testimonials ORDER BY created_at DESC
                """
        ).stream().map(row -> map(
            "id", value(row, "id"), "customerName", value(row, "customerName"),
            "location", value(row, "location"), "rating", number(value(row, "rating")),
            "comment", value(row, "comment"), "avatarUrl", value(row, "avatarUrl")
        )).toList();
    }

    public Map<String, Object> createTestimonial(Map<String, Object> input) {
        Map<String, Object> testimonial = normalizeTestimonial(input);
        String id = id();
        jdbc.update(
            """
                INSERT INTO testimonials (id, customer_name, location, rating, comment, avatar_url)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
            id, value(testimonial, "customerName"), value(testimonial, "location"),
            value(testimonial, "rating"), value(testimonial, "comment"), value(testimonial, "avatarUrl")
        );
        return requireTestimonial(id);
    }

    public Map<String, Object> updateTestimonial(String id, Map<String, Object> input) {
        Map<String, Object> testimonial = normalizeTestimonial(input);
        int changed = jdbc.update(
            """
                UPDATE testimonials SET customer_name = ?, location = ?, rating = ?, comment = ?, avatar_url = ?
                WHERE id = ?
                """,
            value(testimonial, "customerName"), value(testimonial, "location"),
            value(testimonial, "rating"), value(testimonial, "comment"),
            value(testimonial, "avatarUrl"), id
        );
        if (changed == 0 && !exists("SELECT COUNT(*) FROM testimonials WHERE id = ?", id)) {
            throw notFound("Testimonial not found.");
        }
        return requireTestimonial(id);
    }

    public void deleteTestimonial(String id) {
        if (jdbc.update("DELETE FROM testimonials WHERE id = ?", id) == 0) throw notFound("Testimonial not found.");
    }

    public Map<String, Object> getSocialSettings() {
        List<Map<String, Object>> rows = jdbc.queryForList(
            """
                SELECT instagram_handle AS instagramHandle, instagram_url AS instagramUrl,
                       facebook_url AS facebookUrl, twitter_url AS twitterUrl
                FROM social_settings ORDER BY updated_at DESC LIMIT 1
                """
        );
        if (rows.isEmpty()) return map("instagramHandle", "", "instagramUrl", "", "facebookUrl", null, "twitterUrl", null);
        Map<String, Object> row = rows.get(0);
        return map(
            "instagramHandle", value(row, "instagramHandle"), "instagramUrl", value(row, "instagramUrl"),
            "facebookUrl", value(row, "facebookUrl"), "twitterUrl", value(row, "twitterUrl")
        );
    }

    public Map<String, Object> updateSocialSettings(Map<String, Object> input) {
        String handle = requiredText(input.get("instagramHandle"), "Instagram handle", 140);
        String url = requiredText(input.get("instagramUrl"), "Instagram URL", 1024);
        String facebook = optionalText(input.get("facebookUrl"), 1024);
        String twitter = optionalText(input.get("twitterUrl"), 1024);
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT id FROM social_settings ORDER BY updated_at DESC LIMIT 1"
        );
        if (rows.isEmpty()) {
            jdbc.update(
                """
                    INSERT INTO social_settings (id, instagram_handle, instagram_url, facebook_url, twitter_url)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                id(), handle, url, facebook, twitter
            );
        } else {
            jdbc.update(
                """
                    UPDATE social_settings SET instagram_handle = ?, instagram_url = ?, facebook_url = ?, twitter_url = ?
                    WHERE id = ?
                    """,
                handle, url, facebook, twitter, value(rows.get(0), "id")
            );
        }
        return map("instagramHandle", handle, "instagramUrl", url, "facebookUrl", facebook, "twitterUrl", twitter);
    }

    public List<Map<String, Object>> listOrders() {
        List<Map<String, Object>> orders = jdbc.queryForList(
            """
                SELECT o.id, o.order_number AS orderNumber, o.user_id AS userId, o.status,
                       o.payment_status AS paymentStatus, o.tracking_number AS trackingNumber,
                       o.summary, o.created_at AS createdAt, a.full_name AS customerName,
                       a.city, a.state, a.phone
                FROM orders o INNER JOIN addresses a ON a.id = o.shipping_address_id
                ORDER BY o.created_at DESC
                """
        );
        if (orders.isEmpty()) return List.of();
        Map<String, List<Map<String, Object>>> itemsByOrder = new HashMap<>();
        String orderPlaceholders = String.join(", ", java.util.Collections.nCopies(orders.size(), "?"));
        for (Map<String, Object> item : jdbc.queryForList(
            """
                SELECT id, order_id AS orderId, product_id AS productId, product_slug AS productSlug,
                       name, image_url AS imageUrl, size, quantity, unit_price AS unitPrice,
                       discount_percent AS discountPercent
                FROM order_items WHERE order_id IN (%s) ORDER BY id
                """.formatted(orderPlaceholders),
            orders.stream().map(order -> value(order, "id")).toArray()
        )) {
            String orderId = String.valueOf(value(item, "orderId"));
            itemsByOrder.computeIfAbsent(orderId, ignored -> new ArrayList<>()).add(map(
                "id", value(item, "id"), "productId", value(item, "productId"),
                "productSlug", value(item, "productSlug"), "name", value(item, "name"),
                "imageUrl", value(item, "imageUrl"), "size", value(item, "size"),
                "quantity", number(value(item, "quantity")), "unitPrice", decimalNumber(value(item, "unitPrice")),
                "discountPercent", decimalNumber(value(item, "discountPercent"))
            ));
        }
        return orders.stream().map(order -> map(
            "id", value(order, "id"), "orderNumber", value(order, "orderNumber"),
            "userId", value(order, "userId"),
            "items", itemsByOrder.getOrDefault(String.valueOf(value(order, "id")), List.of()),
            "shippingAddress", map(
                "fullName", value(order, "customerName"), "city", value(order, "city"),
                "state", value(order, "state"), "phone", value(order, "phone")
            ),
            "summary", parseJson(value(order, "summary"), Map.of()),
            "status", value(order, "status"), "paymentStatus", value(order, "paymentStatus"),
            "trackingNumber", value(order, "trackingNumber"), "createdAt", timestamp(value(order, "createdAt"))
        )).toList();
    }

    public Map<String, Object> updateOrderStatus(String id, Object statusValue) {
        String status = enumValue(statusValue, ORDER_STATUSES, "Order status");
        int changed = jdbc.update("UPDATE orders SET status = ? WHERE id = ?", status, id);
        if (changed == 0 && !exists("SELECT COUNT(*) FROM orders WHERE id = ?", id)) {
            throw notFound("Order not found.");
        }
        return requireOrder(id);
    }

    public Map<String, Object> shipOrder(String id, Object trackingNumberValue) {
        String trackingNumber = requiredText(trackingNumberValue, "Tracking number", 120);
        int changed = jdbc.update(
            "UPDATE orders SET tracking_number = ?, status = 'shipped' WHERE id = ?", trackingNumber, id
        );
        if (changed == 0 && !exists("SELECT COUNT(*) FROM orders WHERE id = ?", id)) {
            throw notFound("Order not found.");
        }
        return requireOrder(id);
    }

    public Map<String, Object> getSalesAnalytics() {
        Map<String, Object> totals = jdbc.queryForMap(
            """
                SELECT SUM(DATE(created_at) = UTC_DATE()) AS ordersToday,
                       SUM(IF(DATE(created_at) = UTC_DATE(),
                           CAST(JSON_UNQUOTE(JSON_EXTRACT(summary, '$.grandTotal')) AS DECIMAL(12,2)), 0)) AS revenueToday,
                       SUM(IF(YEAR(created_at) = YEAR(UTC_DATE()) AND MONTH(created_at) = MONTH(UTC_DATE()),
                           CAST(JSON_UNQUOTE(JSON_EXTRACT(summary, '$.grandTotal')) AS DECIMAL(12,2)), 0)) AS revenueThisMonth,
                       COUNT(*) AS totalOrders,
                       SUM(CAST(JSON_UNQUOTE(JSON_EXTRACT(summary, '$.grandTotal')) AS DECIMAL(12,2))) AS totalRevenue
                FROM orders WHERE status NOT IN ('cancelled', 'returned')
                """
        );
        List<Map<String, Object>> lowStock = jdbc.queryForList(
            """
                SELECT p.id, p.name, COALESCE(SUM(ps.stock), 0) AS stock
                FROM products p LEFT JOIN product_sizes ps ON ps.product_id = p.id
                WHERE p.is_active = TRUE
                GROUP BY p.id, p.name
                HAVING COALESCE(SUM(ps.stock), 0) <= 5
                ORDER BY stock, p.name LIMIT 8
                """
        );
        List<Map<String, Object>> revenueByCategory = jdbc.queryForList(
            """
                SELECT c.name AS category, SUM(oi.unit_price * oi.quantity) AS revenue
                FROM order_items oi
                INNER JOIN orders o ON o.id = oi.order_id
                INNER JOIN products p ON p.id = oi.product_id
                INNER JOIN categories c ON c.id = p.category_id
                WHERE o.status NOT IN ('cancelled', 'returned')
                  AND YEAR(o.created_at) = YEAR(UTC_DATE()) AND MONTH(o.created_at) = MONTH(UTC_DATE())
                GROUP BY c.id, c.name ORDER BY revenue DESC
                """
        );
        Map<String, Object> ordersByStatus = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList("SELECT status, COUNT(*) AS count FROM orders GROUP BY status")) {
            ordersByStatus.put(String.valueOf(value(row, "status")), number(value(row, "count")));
        }
        return map(
            "ordersToday", number(value(totals, "ordersToday")),
            "revenueToday", decimalNumber(value(totals, "revenueToday")),
            "revenueThisMonth", decimalNumber(value(totals, "revenueThisMonth")),
            "totalOrders", number(value(totals, "totalOrders")),
            "totalRevenue", decimalNumber(value(totals, "totalRevenue")),
            "lowStockProducts", lowStock.stream().map(row -> map(
                "id", value(row, "id"), "name", value(row, "name"), "stock", number(value(row, "stock"))
            )).toList(),
            "ordersByStatus", ordersByStatus,
            "revenueByCategory", revenueByCategory.stream().map(row -> map(
                "category", value(row, "category"), "revenue", decimalNumber(value(row, "revenue"))
            )).toList()
        );
    }

    private List<Map<String, Object>> listProducts(String query, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(query, args);
        if (rows.isEmpty()) return List.of();
        Map<String, List<Map<String, Object>>> images = new HashMap<>();
        Map<String, List<Map<String, Object>>> sizes = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
            "SELECT id, product_id AS productId, url, alt, sort_order AS sortOrder FROM product_images ORDER BY sort_order"
        )) {
            String productId = String.valueOf(value(row, "productId"));
            images.computeIfAbsent(productId, ignored -> new ArrayList<>()).add(map(
                "id", value(row, "id"), "url", value(row, "url"),
                "alt", value(row, "alt") == null ? "" : value(row, "alt"), "sortOrder", number(value(row, "sortOrder"))
            ));
        }
        for (Map<String, Object> row : jdbc.queryForList(
            "SELECT product_id AS productId, size, sku, stock FROM product_sizes ORDER BY size"
        )) {
            String productId = String.valueOf(value(row, "productId"));
            sizes.computeIfAbsent(productId, ignored -> new ArrayList<>()).add(map(
                "size", value(row, "size"), "sku", value(row, "sku"), "stock", number(value(row, "stock"))
            ));
        }
        return rows.stream().map(row -> productResponse(row, images, sizes)).toList();
    }

    private Map<String, Object> productResponse(
        Map<String, Object> row,
        Map<String, List<Map<String, Object>>> images,
        Map<String, List<Map<String, Object>>> sizes
    ) {
        String productId = String.valueOf(value(row, "id"));
        BigDecimal basePrice = decimal(value(row, "base_price"), "Price");
        BigDecimal discount = decimal(value(row, "discount_percent"), "Discount");
        BigDecimal effectivePrice = basePrice.multiply(BigDecimal.ONE.subtract(discount.divide(BigDecimal.valueOf(100))))
            .setScale(2, java.math.RoundingMode.HALF_UP);
        return map(
            "id", productId, "slug", value(row, "slug"), "name", value(row, "name"),
            "description", value(row, "description"), "shortDescription", value(row, "short_description"),
            "videoUrl", value(row, "video_url"), "categoryId", value(row, "category_id"),
            "basePrice", basePrice, "discountPercent", discount, "effectivePrice", effectivePrice,
            "estimatedDeliveryDays", number(value(row, "estimated_delivery_days")),
            "isActive", booleanValue(value(row, "is_active")),
            "tags", parseJson(value(row, "tags"), List.of()),
            "customizationOptions", parseJson(value(row, "customization_options"), List.of()),
            "createdAt", timestamp(value(row, "created_at")), "updatedAt", timestamp(value(row, "updated_at")),
            "images", images.getOrDefault(productId, List.of()), "sizes", sizes.getOrDefault(productId, List.of())
        );
    }

    private void replaceProductSizes(String productId, List<Map<String, Object>> sizes) {
        jdbc.update("DELETE FROM product_sizes WHERE product_id = ?", productId);
        for (Map<String, Object> size : sizes) {
            jdbc.update(
                "INSERT INTO product_sizes (id, product_id, size, sku, stock) VALUES (?, ?, ?, ?, ?)",
                id(), productId, value(size, "size"), value(size, "sku"), value(size, "stock")
            );
        }
    }

    private void replaceProductImages(String productId, List<Map<String, Object>> images) {
        jdbc.update("DELETE FROM product_images WHERE product_id = ?", productId);
        for (Map<String, Object> image : images) {
            jdbc.update(
                "INSERT INTO product_images (id, product_id, url, alt, sort_order) VALUES (?, ?, ?, ?, ?)",
                id(), productId, value(image, "url"), value(image, "alt"), value(image, "sortOrder")
            );
        }
    }

    private List<Map<String, Object>> normalizeSizes(Object value, String slug) {
        if (value == null) return List.of();
        if (!(value instanceof List<?> entries)) throw badRequest("Invalid product size data.");
        List<Map<String, Object>> normalized = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> item)) throw badRequest("Invalid product size data.");
            String size = enumValue(item.get("size"), SIZES, "Size");
            if (!seen.add(size)) throw badRequest("Product sizes must be unique.");
            int stock = nonNegativeInteger(item.get("stock"), "Stock");
            Object skuValue = item.get("sku");
            String sku = skuValue instanceof String text && !text.isBlank()
                ? text.trim() : slug.toUpperCase().replaceAll("[^A-Z0-9]+", "-") + "-" + size;
            normalized.add(map("size", size, "stock", stock, "sku", requiredText(sku, "SKU", 80)));
        }
        return normalized;
    }

    private List<Map<String, Object>> normalizeImages(Object value, String productName) {
        if (value == null) return List.of();
        if (!(value instanceof List<?> entries)) throw badRequest("Invalid product image data.");
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            Object entry = entries.get(index);
            if (!(entry instanceof Map<?, ?> item)) throw badRequest("Invalid product image data.");
            Object sortOrder = item.get("sortOrder");
            int order = sortOrder == null ? index : nonNegativeInteger(sortOrder, "Image sort order");
            String alt = optionalText(item.get("alt"), 255);
            normalized.add(map(
                "url", requiredText(item.get("url"), "Image URL", 1024),
                "alt", alt == null ? productName : alt, "sortOrder", order
            ));
        }
        return normalized;
    }

    private Map<String, Object> normalizeBanner(Map<String, Object> input) {
        int sortOrder = nonNegativeInteger(input.getOrDefault("sortOrder", 0), "Display order");
        return map(
            "title", requiredText(input.get("title"), "Title", 220),
            "subtitle", optionalText(input.get("subtitle"), 512),
            "type", enumValue(input.getOrDefault("type", "image"), List.of("image", "video"), "Media type"),
            "mediaUrl", requiredText(input.get("mediaUrl"), "Media URL", 1024),
            "thumbnailUrl", optionalText(input.get("thumbnailUrl"), 1024),
            "linkUrl", optionalText(input.get("linkUrl"), 1024), "sortOrder", sortOrder
        );
    }

    private Map<String, Object> normalizeTestimonial(Map<String, Object> input) {
        int rating = positiveInteger(input.getOrDefault("rating", 5), "Rating");
        if (rating > 5) throw badRequest("Rating must be between 1 and 5.");
        return map(
            "customerName", requiredText(input.get("customerName"), "Customer name", 140),
            "location", requiredText(input.get("location"), "Location", 140), "rating", rating,
            "comment", requiredText(input.get("comment"), "Comment", 10000),
            "avatarUrl", optionalText(input.get("avatarUrl"), 1024)
        );
    }

    private Map<String, Object> requireProduct(String id) {
        List<Map<String, Object>> products = listProducts("SELECT * FROM products WHERE id = ?", id);
        return products.stream().filter(product -> id.equals(value(product, "id"))).findFirst()
            .orElseThrow(() -> notFound("Product not found."));
    }

    private Map<String, Object> requireCustomer(String id) {
        return one(
            """
                SELECT id, name, email, phone, role, admin_role AS adminRole,
                       is_blocked AS isBlocked, created_at AS createdAt FROM users WHERE id = ?
                """,
            id
        ).map(row -> map(
            "id", value(row, "id"), "name", value(row, "name"), "email", value(row, "email"),
            "phone", value(row, "phone"), "role", value(row, "role"), "adminRole", value(row, "adminRole"),
            "isBlocked", booleanValue(value(row, "isBlocked")), "createdAt", timestamp(value(row, "createdAt"))
        )).orElseThrow(() -> notFound("Customer not found."));
    }

    private Map<String, Object> requireBanner(String id) {
        return listBanners().stream().filter(row -> id.equals(value(row, "id"))).findFirst()
            .orElseThrow(() -> notFound("Banner not found."));
    }

    private Map<String, Object> requireTestimonial(String id) {
        return listTestimonials().stream().filter(row -> id.equals(value(row, "id"))).findFirst()
            .orElseThrow(() -> notFound("Testimonial not found."));
    }

    private Map<String, Object> requireOrder(String id) {
        return listOrders().stream().filter(row -> id.equals(value(row, "id"))).findFirst()
            .orElseThrow(() -> notFound("Order not found."));
    }

    private java.util.Optional<Map<String, Object>> one(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        return rows.stream().findFirst();
    }

    private boolean exists(String sql, Object... args) {
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count != null && count > 0;
    }

    private String email(Object value) {
        String email = requiredText(value, "Email", 255);
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw badRequest("Enter a valid email address.");
        return email;
    }

    private static String requiredText(Object value, String name, int maximum) {
        if (!(value instanceof String text) || text.trim().isEmpty() || text.length() > maximum) {
            throw badRequest(name + " is required and must be at most " + maximum + " characters.");
        }
        return text.trim();
    }

    private static String optionalText(Object value, int maximum) {
        if (value == null || "".equals(value)) return null;
        if (!(value instanceof String text) || text.length() > maximum) {
            throw badRequest("Text fields must be at most " + maximum + " characters.");
        }
        return text.trim();
    }

    private static String enumValue(Object value, List<String> allowed, String label) {
        if (!(value instanceof String text) || !allowed.contains(text)) throw badRequest(label + " is invalid.");
        return text;
    }

    private static BigDecimal decimal(Object value, String label) {
        try {
            if (value == null || value instanceof Boolean) throw new NumberFormatException();
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException exception) {
            throw badRequest(label + " must be a valid number.");
        }
    }

    private static int positiveInteger(Object value, String label) {
        int parsed = integer(value, label);
        if (parsed < 1) throw badRequest(label + " must be a positive integer.");
        return parsed;
    }

    private static int nonNegativeInteger(Object value, String label) {
        int parsed = integer(value, label);
        if (parsed < 0) throw badRequest(label + " must be a non-negative integer.");
        return parsed;
    }

    private static int integer(Object value, String label) {
        try {
            if (value == null || value instanceof Boolean) throw new NumberFormatException();
            return new BigDecimal(String.valueOf(value)).intValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw badRequest(label + " must be an integer.");
        }
    }

    private static boolean booleanValue(Object value, String label) {
        if (value instanceof Boolean bool) return bool;
        if (value instanceof Number number) return number.intValue() != 0;
        throw badRequest(label + " must be a boolean.");
    }

    private static boolean booleanValue(Object value) {
        return Boolean.TRUE.equals(value) || value instanceof Number number && number.intValue() != 0;
    }

    private static int number(Object value) {
        if (value instanceof Number number) return number.intValue();
        return value == null ? 0 : Integer.parseInt(value.toString());
    }

    private static BigDecimal decimalNumber(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw badRequest("Request contains a value that cannot be stored as JSON.");
        }
    }

    private Object parseJson(Object value, Object fallback) {
        if (value == null) return fallback;
        try {
            return value instanceof String text
                ? objectMapper.readValue(text, Object.class)
                : objectMapper.readValue(value.toString(), Object.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Database contains invalid JSON data.", exception);
        }
    }

    private static String timestamp(Object value) {
        if (value instanceof Timestamp timestamp) return timestamp.toLocalDateTime().toString();
        return value == null ? null : value.toString().replace(' ', 'T');
    }

    private static void addIfPresent(
        Map<String, Object> input,
        String inputName,
        String column,
        java.util.function.Function<Object, Object> normalizer,
        List<String> assignments,
        List<Object> values
    ) {
        if (input.containsKey(inputName)) add(assignments, values, column, normalizer.apply(input.get(inputName)));
    }

    private static void add(List<String> assignments, List<Object> values, String column, Object value) {
        assignments.add(column + " = ?");
        values.add(value);
    }

    private static Object value(Map<String, Object> row, String name) {
        if (row.containsKey(name)) return row.get(name);
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) return entry.getValue();
        }
        return null;
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            result.put((String) pairs[index], pairs[index + 1]);
        }
        return result;
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }

    private static AdminApiException badRequest(String message) {
        return new AdminApiException(message, 400);
    }

    private static AdminApiException notFound(String message) {
        return new AdminApiException(message, 404);
    }
}
