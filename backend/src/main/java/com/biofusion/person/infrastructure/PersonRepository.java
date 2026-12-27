package com.biofusion.person.infrastructure;

import com.biofusion.person.domain.Person;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface PersonRepository extends JpaRepository<Person, UUID> {
    Page<Person> findByExternalRef(String externalRef, Pageable pageable);

    @Query("select p from Person p where lower(p.fullName) like lower(concat(:prefix, '%'))")
    Page<Person> findByNamePrefix(@Param("prefix") String prefix, Pageable pageable);
}