package com.aviationzone.api.dto;

import com.aviationzone.domain.model.ChartEntry;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ChartReferenceResponse(
        String chartName,
        String chartSequence,
        String pdfName,
        String pdfUrl,
        Boolean didChange,
        String changePdfName,
        String changePdfUrl) {

    public static ChartReferenceResponse from(ChartEntry e) {
        return new ChartReferenceResponse(
                e.chartName(),
                e.chartSequence(),
                e.pdfName(),
                e.pdfUrl(),
                e.didChange(),
                e.changePdfName(),
                e.changePdfUrl());
    }
}
