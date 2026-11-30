package utb.fai.RESTAPIServer;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
public class UserController {

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // GET /users - zoznam vsetkych pouzivatelov
    @GetMapping
    public List<MyUser> getAllUsers() {
        return userRepository.findAll();
    }

    // GET /users/search?name=&email=&phoneNumber=
    @GetMapping("/search")
    public List<MyUser> searchUsers(@RequestParam(required = false) String name,
                                    @RequestParam(required = false) String email,
                                    @RequestParam(required = false) String phoneNumber) {
        String n = lowerOrNull(name);
        String e = lowerOrNull(email);
        // "+" v URL sa dekoduje ako medzera, v telefonnom cisle medzera nebyva
        String p = (phoneNumber == null || phoneNumber.isBlank()) ? null
                : phoneNumber.replace(' ', '+').trim();

        return userRepository.findAll().stream()
                .filter(u -> n == null || (u.getName() != null && u.getName().toLowerCase(Locale.ROOT).contains(n)))
                .filter(u -> e == null || (u.getEmail() != null && u.getEmail().toLowerCase(Locale.ROOT).contains(e)))
                .filter(u -> p == null || (u.getPhoneNumber() != null && u.getPhoneNumber().contains(p)))
                .toList();
    }

    // GET /users/{id}
    @GetMapping("/{id}")
    public ResponseEntity<MyUser> getUserById(@PathVariable Long id) {
        return userRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    // POST /users - vytvorenie noveho pouzivatela
    @PostMapping
    public ResponseEntity<MyUser> createUser(@RequestBody MyUser user) {
        if (user == null || !user.isUserDataValid())
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        try {
            user.setId(null); // id prideluje server
            MyUser saved = userRepository.save(user);
            return ResponseEntity.status(HttpStatus.CREATED).body(saved);
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    // PUT /users/{id} - aktualizacia pouzivatela
    @PutMapping("/{id}")
    public ResponseEntity<MyUser> updateUser(@PathVariable Long id, @RequestBody MyUser data) {
        try {
            Optional<MyUser> existing = userRepository.findById(id);
            if (existing.isEmpty())
                return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
            if (data == null || !data.isUserDataValid())
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();

            MyUser user = existing.get();
            user.setName(data.getName());
            user.setEmail(data.getEmail());
            user.setPhoneNumber(data.getPhoneNumber());
            return ResponseEntity.ok(userRepository.save(user));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    // DELETE /users/{id} - vrati zmazaneho pouzivatela
    @DeleteMapping("/{id}")
    public ResponseEntity<MyUser> deleteUser(@PathVariable Long id) {
        try {
            Optional<MyUser> existing = userRepository.findById(id);
            if (existing.isEmpty())
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
            userRepository.delete(existing.get());
            return ResponseEntity.ok(existing.get());
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    // DELETE /users - zmaze vsetkych, vrati []
    @DeleteMapping
    public ResponseEntity<List<MyUser>> deleteAllUsers() {
        try {
            userRepository.deleteAll();
            return ResponseEntity.ok(List.of());
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    private static String lowerOrNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim().toLowerCase(Locale.ROOT);
    }
}