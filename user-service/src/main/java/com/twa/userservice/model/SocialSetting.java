package com.twa.userservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "social_settings")
public class SocialSetting {
    @Id
    @Column(nullable = false, length = 36, columnDefinition = "CHAR(36)")
    private String id;

    @Column(name = "instagram_handle", nullable = false, length = 140)
    private String instagramHandle;

    @Column(name = "instagram_url", nullable = false, length = 1024)
    private String instagramUrl;

    @Column(name = "facebook_url", length = 1024)
    private String facebookUrl;

    @Column(name = "twitter_url", length = 1024)
    private String twitterUrl;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
