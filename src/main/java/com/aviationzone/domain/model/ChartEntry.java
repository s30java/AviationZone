package com.aviationzone.domain.model;

public record ChartEntry(
        String chartName,
        String chartSequence,
        String pdfName,
        String pdfUrl,
        Boolean didChange,
        String changePdfName,
        String changePdfUrl) {}
