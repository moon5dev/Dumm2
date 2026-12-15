package dev.moon5.dumm2.cell;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;

@Entity
@Getter
class Stacker {
    @Id
    private String code;

    private long revision;
    private String cathodeLot;
    private String anodeLot;
    private String separatorLot;

    enum Slot {
        CATHODE,
        ANODE,
        SEPARATOR
    }

    String lotAt(Slot slot) {
        return switch (slot) {
            case CATHODE -> cathodeLot;
            case ANODE -> anodeLot;
            case SEPARATOR -> separatorLot;
        };
    }

    void mount(Slot slot, String lot) {
        switch (slot) {
            case CATHODE -> cathodeLot = lot;
            case ANODE -> anodeLot = lot;
            case SEPARATOR -> separatorLot = lot;
        }
        revision++;
    }

    boolean ready() {
        return cathodeLot != null && anodeLot != null && separatorLot != null;
    }
}
