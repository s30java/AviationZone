package com.aviationzone.domain.model;

import lombok.NonNull;
import lombok.Value;

@Value
public class Airport {

    @NonNull
    String icao;

    String iata;
    String name;
    String city;
    String region;
    String country;
    String timezone;
    Double latitude;
    Double longitude;
    Integer elevationFeet;
    Boolean military;
}
