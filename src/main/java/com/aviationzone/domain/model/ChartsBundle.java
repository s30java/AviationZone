package com.aviationzone.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ChartsBundle(Map<String, List<ChartEntry>> categories) {

    public ChartsBundle {
        var c = categories == null ? Map.<String, List<ChartEntry>>of() : categories;
        categories = Collections.unmodifiableMap(new LinkedHashMap<>(c));
    }

    public static ChartsBundle empty() {
        return new ChartsBundle(Map.of());
    }
}
