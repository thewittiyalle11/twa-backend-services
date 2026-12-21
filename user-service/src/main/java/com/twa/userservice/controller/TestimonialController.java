package com.twa.userservice.controller;

import com.twa.userservice.dto.TestimonialResponse;
import com.twa.userservice.service.TestimonialService;
import com.twa.userservice.service.AdminDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class TestimonialController {
    private final TestimonialService testimonialService;
    private final AdminDataService adminDataService;

    public TestimonialController(TestimonialService testimonialService, AdminDataService adminDataService) {
        this.testimonialService = testimonialService;
        this.adminDataService = adminDataService;
    }

    @GetMapping("/testimonials")
    public List<TestimonialResponse> getTestimonials() {
        return testimonialService.getTestimonials();
    }

    @GetMapping("/public/testimonials")
    public List<Map<String, Object>> getPublicTestimonials() {
        return adminDataService.listTestimonials();
    }
}
