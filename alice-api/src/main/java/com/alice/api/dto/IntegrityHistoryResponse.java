package com.alice.api.dto;

public record IntegrityHistoryResponse(
    long checkId,
    long performedAt,
    String performedByPK,
    String performedByName,
    int blocksChecked,
    String result,
    Integer mismatchedBlockHeight,
    String notes
) {}
