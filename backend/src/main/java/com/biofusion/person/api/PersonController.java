package com.biofusion.person.api;

import com.biofusion.person.application.PersonService;
import com.biofusion.person.api.PersonDtos.*;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/persons")
public class PersonController {
    private final PersonService service;

    public PersonController(PersonService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    View create(@Valid @RequestBody Create r) {
        return View.of(service.register(r.externalRef(), r.fullName(), r.dateOfBirth()));
    }

    @GetMapping("/{id}")
    View get(@PathVariable UUID id) {
        return View.of(service.get(id));
    }

    @GetMapping
    PageView search(@RequestParam(required = false) String externalRef,
                    @RequestParam(required = false) String name,
                    @RequestParam(defaultValue = "0") int page,
                    @RequestParam(defaultValue = "20") int size) {
        var result = service.search(externalRef, name, page, size);
        return new PageView(result.map(View::of).getContent(),
                result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @PatchMapping("/{id}")
    View update(@PathVariable UUID id, @Valid @RequestBody Update r) {
        return View.of(service.correct(id, r.fullName(), r.dateOfBirth(),
                r.status(), r.reason(), r.version()));
    }
}