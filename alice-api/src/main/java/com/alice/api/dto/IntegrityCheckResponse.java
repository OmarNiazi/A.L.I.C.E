package com.alice.api.dto;

public record IntegrityCheckResponse(
    String result,                  // INTACT | TAMPERED | INCOMPLETE
    int blocksChecked,
    Integer mismatchedBlockHeight,  // null when INTACT
    String notes,                   // null when INTACT
    long performedAt
) {}
