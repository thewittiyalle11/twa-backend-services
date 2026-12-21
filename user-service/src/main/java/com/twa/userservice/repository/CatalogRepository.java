package com.twa.userservice.repository;

import com.twa.userservice.model.Category;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CatalogRepository extends JpaRepository<Category, String> {
    List<Category> findAllByOrderBySortOrderAsc();

    @Query(value = """
        SELECT instagram_handle AS instagramHandle,
               instagram_url AS instagramUrl,
               facebook_url AS facebookUrl,
               twitter_url AS twitterUrl
        FROM social_settings
        ORDER BY updated_at DESC, id ASC
        LIMIT 1
        """, nativeQuery = true)
    Optional<SocialSettingsProjection> findSocialSettings();

    interface SocialSettingsProjection {
        String getInstagramHandle();
        String getInstagramUrl();
        String getFacebookUrl();
        String getTwitterUrl();
    }
}
