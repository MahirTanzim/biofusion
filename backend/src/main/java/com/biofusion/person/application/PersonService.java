package com.biofusion.person.application;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.person.domain.*;
import com.biofusion.person.infrastructure.PersonRepository;
import com.biofusion.shared.ApiException;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PersonService {
    private final PersonRepository repository;
    private final AuditRecorder audit;

    public PersonService(PersonRepository repository, AuditRecorder audit) {
        this.repository = repository;
        this.audit = audit;
    }

    public Person register(String ref, String name, LocalDate dob) {
        try {
            var person = repository.saveAndFlush(new Person(ref, name.strip(), dob));
            audit.record("PERSON_REGISTERED", person.getId(), null);
            return person;
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_REFERENCE",
                    "External reference already exists");
        }
    }

    @Transactional(readOnly = true)
    public Person get(UUID id) {
        return repository.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Person not found"));
    }

    @Transactional(readOnly = true)
    public Page<Person> search(String ref, String name, int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by("createdAt").descending());
        return ref != null
                ? repository.findByExternalRef(ref, pageable)
                : repository.findByNamePrefix(name == null ? "" : name, pageable);
    }

    public Person correct(UUID id, String name, LocalDate dob, PersonStatus status,
                          String reason, int version) {
        var person = get(id);
        if (person.getVersion() != version) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Record changed, reload it");
        }
        person.correct(name == null ? null : name.strip(), dob, status);
        repository.flush();
        audit.record("PERSON_CORRECTED", id, reason);
        return person;
    }
}