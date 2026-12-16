package dev.moon5.dumm2.cell;

import java.time.Instant;

record CellResponse(
        String cellId,
        String orderNo,
        String stackerCode,
        String cathodeLot,
        String anodeLot,
        String separatorLot,
        Instant assembledAt) {
    static CellResponse from(StackingResult result) {
        var cell = result.getCell();
        return new CellResponse(
                CellId.format(cell.getId()),
                cell.getOrderNo(),
                result.getStackerCode(),
                result.getCathodeLot(),
                result.getAnodeLot(),
                result.getSeparatorLot(),
                result.getCompletedAt());
    }
}
