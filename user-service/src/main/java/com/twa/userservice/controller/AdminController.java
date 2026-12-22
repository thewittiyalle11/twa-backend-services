package com.twa.userservice.controller;

import com.twa.userservice.service.AdminDataService;
import com.twa.userservice.service.AdminSessionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminDataService adminDataService;
    private final AdminSessionService adminSessionService;

    public AdminController(AdminDataService adminDataService, AdminSessionService adminSessionService) {
        this.adminDataService = adminDataService;
        this.adminSessionService = adminSessionService;
    }

    @GetMapping("/analytics/sales")
    public Map<String, Object> getSalesAnalytics(@CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token) {
        requireAdmin(token);
        return adminDataService.getSalesAnalytics();
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> listOrders(@CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token) {
        requireAdmin(token);
        return adminDataService.listOrders();
    }

    @PatchMapping("/orders/{id}")
    public Map<String, Object> updateOrder(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.updateOrderStatus(id, body.get("status"));
    }

    @PostMapping("/orders/{id}/ship")
    public Map<String, Object> shipOrder(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.shipOrder(id, body.get("trackingNumber"));
    }

    @GetMapping("/users")
    public List<Map<String, Object>> listCustomers(@CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token) {
        requireAdmin(token);
        return adminDataService.listCustomers();
    }

    @PostMapping("/users")
    public ResponseEntity<Map<String, Object>> createCustomer(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(adminDataService.createCustomer(body));
    }

    @PatchMapping("/users/{id}")
    public Map<String, Object> updateCustomer(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.updateCustomer(id, body);
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteCustomer(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id
    ) {
        requireAdmin(token);
        adminDataService.deleteCustomer(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/products")
    public ResponseEntity<Map<String, Object>> createProduct(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(adminDataService.createProduct(body));
    }

    @GetMapping("/products")
    public List<Map<String, Object>> listProducts(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token
    ) {
        requireAdmin(token);
        return adminDataService.listProducts();
    }

    @PatchMapping("/products/{id}")
    public Map<String, Object> updateProduct(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.updateProduct(id, body);
    }

    @DeleteMapping("/products/{id}")
    public ResponseEntity<Void> deleteProduct(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id
    ) {
        requireAdmin(token);
        adminDataService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/banners")
    public List<Map<String, Object>> listBanners(@CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token) {
        requireAdmin(token);
        return adminDataService.listBanners();
    }

    @PostMapping("/banners")
    public ResponseEntity<Map<String, Object>> createBanner(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(adminDataService.createBanner(body));
    }

    @PatchMapping("/banners/{id}")
    public Map<String, Object> updateBanner(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.updateBanner(id, body);
    }

    @DeleteMapping("/banners/{id}")
    public ResponseEntity<Void> deleteBanner(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id
    ) {
        requireAdmin(token);
        adminDataService.deleteBanner(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/testimonials")
    public List<Map<String, Object>> listTestimonials(@CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token) {
        requireAdmin(token);
        return adminDataService.listTestimonials();
    }

    @PostMapping("/testimonials")
    public ResponseEntity<Map<String, Object>> createTestimonial(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(adminDataService.createTestimonial(body));
    }

    @PatchMapping("/testimonials/{id}")
    public Map<String, Object> updateTestimonial(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.updateTestimonial(id, body);
    }

    @DeleteMapping("/testimonials/{id}")
    public ResponseEntity<Void> deleteTestimonial(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @PathVariable String id
    ) {
        requireAdmin(token);
        adminDataService.deleteTestimonial(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/settings/social")
    public Map<String, Object> getSocialSettings(@CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token) {
        requireAdmin(token);
        return adminDataService.getSocialSettings();
    }

    @PatchMapping("/settings/social")
    public Map<String, Object> updateSocialSettings(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token,
        @RequestBody Map<String, Object> body
    ) {
        requireAdmin(token);
        return adminDataService.updateSocialSettings(body);
    }

    private void requireAdmin(String token) {
        if (!adminSessionService.isValidSession(token)) {
            throw new AdminAccessDeniedException();
        }
    }
}
