package utb.fai.soapservice.Model;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/**
 * Entita knihy, ktera je ukladana do databaze
 */
@Entity
public class BookPersistent {

    // id nastavuje LibraryService (pouzije id z poziadavky)
    @Id
    private Long id;

    private String title;

    // kniha nemoze byt bez autora, pri zmazani autora sa zmazu aj jeho knihy
    @ManyToOne(optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private AuthorPersistent author;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public AuthorPersistent getAuthor() { return author; }
    public void setAuthor(AuthorPersistent author) { this.author = author; }
}
