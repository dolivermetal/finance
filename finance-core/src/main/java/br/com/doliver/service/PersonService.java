package br.com.doliver.service;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import br.com.doliver.database.entity.PersonEntity;
import br.com.doliver.database.repository.impl.PersonSpringDataRepository;
import br.com.doliver.domain.Person;

@Slf4j
@Service
@AllArgsConstructor
public class PersonService {

    private final PersonSpringDataRepository repository;

    public Person create(final Person person) {
        log.info("msg=creating person, person={}", person);
        return repository.save(new PersonEntity(person));
    }

    public Person find(final String code) {
        log.info("msg=finding person, code={}", code);
        return repository.findByCode(UUID.fromString(code));
    }
}
