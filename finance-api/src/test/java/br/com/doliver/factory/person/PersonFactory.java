package br.com.doliver.factory.person;

import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import br.com.doliver.database.entity.PersonEntity;
import br.com.doliver.database.repository.impl.PersonSpringDataRepository;
import br.com.leonardoferreira.jbacon.JBacon;

@Component
@RequiredArgsConstructor
public class PersonFactory extends JBacon<PersonEntity> {

    private final PersonSpringDataRepository repository;

    private static final String NAME = "Nome";

    @Override
    protected PersonEntity getDefault() {
        final PersonEntity person = new PersonEntity();
        person.setCode(UUID.randomUUID());
        person.setName(NAME);
        person.setCreationDate(LocalDateTime.now());
        return person;
    }

    @Override
    protected PersonEntity getEmpty() {
        return new PersonEntity();
    }

    @Override
    protected void persist(final PersonEntity person) {
        repository.save(person);
    }
}
