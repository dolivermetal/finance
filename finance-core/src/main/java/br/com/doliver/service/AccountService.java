package br.com.doliver.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import br.com.doliver.database.entity.AccountEntity;
import br.com.doliver.database.entity.PersonEntity;
import br.com.doliver.database.repository.AccountRepository;
import br.com.doliver.database.repository.impl.PersonSpringDataRepository;
import br.com.doliver.domain.Account;

@Slf4j
@Service
@AllArgsConstructor
public class AccountService {

    private final AccountRepository repository;

    private final PersonSpringDataRepository personRepository;

    public Account create(final Account account, final UUID personCode) {
        log.info("msg=saving account on database, account={}", account);
        final PersonEntity personEntity = personRepository.findByCode(personCode);
        final AccountEntity accountEntity = new AccountEntity(account, personEntity);
        return repository.save(accountEntity);
    }

    public Account find(final String code) {
        log.info("msg=finding account, code={}", code);
        return repository.findByCode(UUID.fromString(code));
    }

    public List<Account> list() {
        log.info("msg=listing all accounts");
        final List<Account> accounts = new ArrayList<>();
        repository.findAll()
            .forEach(accounts::add);
        return accounts;
    }
}
