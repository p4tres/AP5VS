package utb.fai.soapservice.Model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Entita autora, ktera je ukladana do databaze
 */
@Entity
public class AuthorPersistent {

    // id nastavuje LibraryService (pouzije id z poziadavky)
    @Id
    private Long id;

    private String name;

    private String surname;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSurname() { return surname; }
    public void setSurname(String surname) { this.surname = surname; }
}
