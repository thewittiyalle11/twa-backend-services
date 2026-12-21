package com.twa.userservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.twa.userservice.repository.CatalogRepository.SocialSettingsProjection;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SocialSettingsResponse(
    String instagramHandle,
    String instagramUrl,
    String facebookUrl,
    String twitterUrl
) {
    public static SocialSettingsResponse from(SocialSettingsProjection settings) {
        return new SocialSettingsResponse(
            settings.getInstagramHandle(),
            settings.getInstagramUrl(),
            settings.getFacebookUrl(),
            settings.getTwitterUrl()
        );
    }
}
