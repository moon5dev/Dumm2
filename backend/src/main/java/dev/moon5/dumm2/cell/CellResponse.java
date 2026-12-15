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
    static CellResponse from(AssembledCell cell) {
        return new CellResponse(
                CellId.format(cell.getId()),
                cell.getOrderNo(),
                cell.getStackerCode(),
                cell.getCathodeLot(),
                cell.getAnodeLot(),
                cell.getSeparatorLot(),
                cell.getAssembledAt());
    }
}
