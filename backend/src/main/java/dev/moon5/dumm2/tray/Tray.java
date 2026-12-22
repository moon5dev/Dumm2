package dev.moon5.dumm2.tray;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;

@Entity
@Getter
class Tray {
    @Id
    private String code;
}
