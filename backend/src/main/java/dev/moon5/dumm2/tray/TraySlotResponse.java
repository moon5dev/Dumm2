package dev.moon5.dumm2.tray;

import dev.moon5.dumm2.cell.CellId;
import java.time.Instant;

record TraySlotResponse(String trayCode, int slotNo, String cellId, Instant loadedAt) {
    static TraySlotResponse from(TraySlot slot) {
        String id = slot.getCellId() == null ? null : CellId.format(slot.getCellId());
        return new TraySlotResponse(slot.getTrayCode(), slot.getSlotNo(), id, slot.getLoadedAt());
    }
}
