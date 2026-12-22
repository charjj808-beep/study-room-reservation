package cn.studyroom;

import jakarta.persistence.*;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

enum Role { STUDENT, ADMIN }

@Entity
@Table(name = "user_account")
class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String username;
    String passwordHash;
    String displayName;
    @Enumerated(EnumType.STRING)
    Role role;
    boolean enabled = true;

    protected Account() {}

    Account(String username, String passwordHash, String displayName, Role role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role;
    }
}

interface Accounts extends JpaRepository<Account, Long> {
    Optional<Account> findByUsername(String username);
}
