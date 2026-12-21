package com.twa.userservice.controller;

import com.twa.userservice.dto.CategoryResponse;
import com.twa.userservice.dto.BannerResponse;
import com.twa.userservice.dto.SocialSettingsResponse;
import com.twa.userservice.service.CatalogService;
import com.twa.userservice.service.AdminDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogService catalogService;
    private final AdminDataService adminDataService;

    public CatalogController(CatalogService catalogService, AdminDataService adminDataService) {
        this.catalogService = catalogService;
        this.adminDataService = adminDataService;
    }

    @GetMapping({"/categories", "/public/categories"})
    public List<CategoryResponse> getCategories() {
        return catalogService.getCategories();
    }

    @GetMapping({"/banners", "/public/banners"})
    public List<BannerResponse> getBanners() {
        return catalogService.getBanners();
    }

    @GetMapping("/settings/social")
    public SocialSettingsResponse getSocialSettings() {
        return catalogService.getSocialSettings();
    }

    @GetMapping("/public/settings/social")
    public Map<String, Object> getPublicSocialSettings() {
        return adminDataService.getSocialSettings();
    }
}
