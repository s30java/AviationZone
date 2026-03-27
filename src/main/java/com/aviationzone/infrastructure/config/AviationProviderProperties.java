package com.aviationzone.infrastructure.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

@ConfigurationProperties(prefix = "aviation")
@Getter
@Setter
public class AviationProviderProperties {

    private String provider = "aviation-api";

    @NestedConfigurationProperty
    private AviationApiProperties aviationApi = new AviationApiProperties();

    public String getActiveProviderName() {
        return provider;
    }
}
