package com.biofusion.person.api;

import com.biofusion.person.domain.*;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PersonDtos {
    public record Create(
            @NotNull @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String externalRef,
            @NotBlank @Size(max = 200) String fullName,
            @PastOrPresent LocalDate dateOfBirth) {}

    public record Update(
            @Pattern(regexp = ".*\\S.*") @Size(max = 200) String fullName,
            @PastOrPresent LocalDate dateOfBirth,
            PersonStatus status,
            @NotBlank @Size(max = 500) String reason,
            @NotNull Integer version) {}

    public record View(UUID id, String externalRef, String fullName,
                       LocalDate dateOfBirth, PersonStatus status, int version) {
        static View of(Person p) {
            return new View(p.getId(), p.getExternalRef(), p.getFullName(),
                    p.getDateOfBirth(), p.getStatus(), p.getVersion());
        }
    }

    public record PageView(List<View> items, int page, int size, long total) {}
}