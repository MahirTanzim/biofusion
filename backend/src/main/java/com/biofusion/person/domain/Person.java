package com.biofusion.person.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "person", schema = "app")
public class Person {
    @Id private UUID id;
    @Column(name = "external_ref", length = 64) private String externalRef;
    @Column(name = "full_name", length = 200) private String fullName;
    @Column(name = "date_of_birth") private LocalDate dateOfBirth;
    @Enumerated(EnumType.STRING) private PersonStatus status;
    @Version private Integer version;
    @Column(name = "created_at") private Instant createdAt;

    protected Person() {}

    public Person(String externalRef, String fullName, LocalDate dateOfBirth) {
        this.id = UUID.randomUUID();
        this.externalRef = externalRef;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.status = PersonStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    public void correct(String name, LocalDate dob, PersonStatus newStatus) {
        if (name != null) fullName = name;
        if (dob != null) dateOfBirth = dob;
        if (newStatus != null) status = newStatus;
    }

    public UUID getId() { return id; }
    public String getExternalRef() { return externalRef; }
    public String getFullName() { return fullName; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public PersonStatus getStatus() { return status; }
    public Integer getVersion() { return version; }
}