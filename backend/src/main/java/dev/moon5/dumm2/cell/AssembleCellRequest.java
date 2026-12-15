package dev.moon5.dumm2.cell;

import jakarta.validation.constraints.*;
import java.util.UUID;

public record AssembleCellRequest(
        @NotBlank @Size(max = 30) String orderNo,
        @NotBlank @Size(max = 20) String stackerCode,
        @NotNull UUID requestId,
        @NotBlank @Size(max = 60) String cathodeLot,
        @NotBlank @Size(max = 60) String anodeLot,
        @NotBlank @Size(max = 60) String separatorLot) {
    boolean matches(String cathode, String anode, String separator) {
        return cathodeLot.strip().equals(cathode)
                && anodeLot.strip().equals(anode)
                && separatorLot.strip().equals(separator);
    }
}
