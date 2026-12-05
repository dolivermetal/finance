package br.com.doliver.database.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

import br.com.doliver.database.entity.CredentialEntity;

public interface CredentialRepository extends JpaRepository<CredentialEntity, Long> {

    Optional<CredentialEntity> findByLogin(String login);

    boolean existsByLogin(String login);

}
