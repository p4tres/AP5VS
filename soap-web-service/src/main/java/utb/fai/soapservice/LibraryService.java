package utb.fai.soapservice;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import utb.fai.soapservice.Model.AuthorPersistent;
import utb.fai.soapservice.Model.BookPersistent;
import utb.fai.soapservice.Repository.AuthorRepository;
import utb.fai.soapservice.Repository.BookRepository;

/**
 * Servis obsahujici aplikacni logiky pro praci s daty (knihy a autori)
 */
@Service
public class LibraryService {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    // ===== Autori =====

    public AuthorPersistent getAuthor(long authorId) {
        return authorRepository.findById(authorId)
                .orElseThrow(() -> new LibraryException("Author with id " + authorId + " not found"));
    }

    @Transactional
    public AuthorPersistent createAuthor(long id, String name, String surname) {
        AuthorPersistent author = new AuthorPersistent();
        author.setId(id > 0 ? id : nextAuthorId());
        author.setName(requireOneWord(name, "name"));
        author.setSurname(requireOneWord(surname, "surname"));
        return authorRepository.save(author);
    }

    @Transactional
    public void deleteAuthor(long authorId) {
        AuthorPersistent author = getAuthor(authorId);
        // najprv zmazeme vsetky knihy autora, potom autora
        bookRepository.deleteAll(bookRepository.findByAuthor_Id(authorId));
        authorRepository.delete(author);
    }

    // ===== Knihy =====

    public BookPersistent getBook(long bookId) {
        return bookRepository.findById(bookId)
                .orElseThrow(() -> new LibraryException("Book with id " + bookId + " not found"));
    }

    @Transactional
    public BookPersistent createBook(long id, String title, long authorId) {
        BookPersistent book = new BookPersistent();
        book.setId(id > 0 ? id : nextBookId());
        book.setTitle(requireText(title, "title"));
        book.setAuthor(getAuthor(authorId)); // autor musi existovat
        return bookRepository.save(book);
    }

    @Transactional
    public BookPersistent updateBook(long bookId, String title, long authorId) {
        BookPersistent book = getBook(bookId); // kniha musi existovat
        book.setTitle(requireText(title, "title"));
        book.setAuthor(getAuthor(authorId));
        return bookRepository.save(book);
    }

    @Transactional
    public void deleteBook(long bookId) {
        bookRepository.delete(getBook(bookId));
    }

    // ===== Validacia =====

    // string musi mat nejaku hodnotu
    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty())
            throw new LibraryException("Parameter '" + field + "' must not be empty");
        return value.trim();
    }

    // meno/priezvisko - neprazdne a len jedno slovo
    private static String requireOneWord(String value, String field) {
        String v = requireText(value, field);
        if (v.matches(".*\\s.*"))
            throw new LibraryException("Parameter '" + field + "' must be a single word");
        return v;
    }

    private long nextAuthorId() {
        return authorRepository.findAll().stream().mapToLong(AuthorPersistent::getId).max().orElse(0) + 1;
    }

    private long nextBookId() {
        return bookRepository.findAll().stream().mapToLong(BookPersistent::getId).max().orElse(0) + 1;
    }
}
