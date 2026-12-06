package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import entity.AdopterPreferences;
import entity.Species;
import entity.User;
import entity.User.Role;
import entity.UserFactory;

class FileUserDataAccessObjectTest {

    @TempDir
    Path folder;

    private Path usersFile;
    private UserFactory factory;

    @BeforeEach
    void setUp() {
        usersFile = folder.resolve("users.json");
        factory = new UserFactory();
    }

    // ---------- Starting up ----------

    @Test
    void missingFileMeansNoUsers() {
        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);

        assertFalse(users.existsById("u1"));
        assertFalse(users.existsByEmail("alice@example.com"));
        assertNull(users.getByEmail("alice@example.com"));
        assertFalse(Files.exists(usersFile));
    }

    @Test
    void malformedJsonIsRejected() throws IOException {
        Files.writeString(usersFile, "not json");

        assertThrows(IllegalStateException.class, () -> new FileUserDataAccessObject(usersFile, factory));
    }

    @Test
    void missingFieldIsRejected() throws IOException {
        final JSONObject user = userJson("u1", "alice@example.com");
        user.remove("passwordHash");
        Files.writeString(usersFile, new JSONArray().put(user).toString());

        assertThrows(IllegalStateException.class, () -> new FileUserDataAccessObject(usersFile, factory));
    }

    @Test
    void unknownRoleIsRejected() throws IOException {
        final JSONObject user = userJson("u1", "alice@example.com");
        user.put("role", "SUPERUSER");
        Files.writeString(usersFile, new JSONArray().put(user).toString());

        assertThrows(IllegalStateException.class, () -> new FileUserDataAccessObject(usersFile, factory));
    }

    @Test
    void duplicateIdIsRejected() throws IOException {
        Files.writeString(usersFile, new JSONArray()
                .put(userJson("u1", "alice@example.com"))
                .put(userJson("u1", "bob@example.com")).toString());

        final IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new FileUserDataAccessObject(usersFile, factory));
        assertTrue(error.getCause().getMessage().contains("Duplicate user ID"));
    }

    @Test
    void duplicateEmailIsRejected() throws IOException {
        Files.writeString(usersFile, new JSONArray()
                .put(userJson("u1", "alice@example.com"))
                .put(userJson("u2", "alice@example.com")).toString());

        final IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new FileUserDataAccessObject(usersFile, factory));
        assertTrue(error.getCause().getMessage().contains("Duplicate user email"));
    }

    @Test
    void handWrittenFileIsLoaded() throws IOException {
        final JSONObject preference = new JSONObject()
                .put("hasChildren", true)
                .put("hasOtherPets", false)
                .put("canHandleMedicalNeeds", true)
                .put("canHandleKitten", false)
                .put("canHandlePregnantAnimal", true)
                .put("preferredSpecies", "CAT");
        Files.writeString(usersFile, new JSONArray()
                .put(userJson("u1", "alice@example.com").put("preference", preference))
                .put(userJson("u2", "bob@example.com")).toString());

        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);

        final AdopterPreferences loaded = users.getByEmail("alice@example.com").getPreference();
        assertEquals(new AdopterPreferences(true, false, true, false, true, Species.CAT), loaded);
        assertNull(users.getByEmail("bob@example.com").getPreference());
    }

    // ---------- Saving ----------

    @Test
    void savedUserCanBeFoundById() {
        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);

        users.save(adopter("u1", "alice@example.com", null));

        assertTrue(users.existsById("u1"));
        assertTrue(users.existsByEmail("alice@example.com"));
        assertEquals("u1", users.getByEmail("alice@example.com").getId());
        assertEquals("Alice", users.getUserName("u1"));
    }

    @Test
    void unknownUserHasNoName() {
        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);

        assertNull(users.getUserName("nobody"));
    }

    @Test
    void savedUsersSurviveARestart() {
        final AdopterPreferences preference = new AdopterPreferences(true, true, false, true, false, Species.CAT);
        final FileUserDataAccessObject first = new FileUserDataAccessObject(usersFile, factory);
        first.save(adopter("u1", "alice@example.com", preference));
        first.save(factory.create("Admin", "a1", "admin@example.com", "hash-admin", Role.ADMIN, null));

        final FileUserDataAccessObject second = new FileUserDataAccessObject(usersFile, factory);

        final User alice = second.getByEmail("alice@example.com");
        assertEquals("Alice", alice.getName());
        assertEquals("u1", alice.getId());
        assertEquals("hash-u1", alice.getPasswordHash());
        assertEquals(Role.ADOPTER, alice.getRole());
        assertEquals(preference, alice.getPreference());

        final User admin = second.getByEmail("admin@example.com");
        assertEquals(Role.ADMIN, admin.getRole());
        assertNull(admin.getPreference());
    }

    @Test
    void preferenceWithoutSpeciesSurvivesARestart() {
        final AdopterPreferences preference = new AdopterPreferences(false, false, false, false, false, null);
        new FileUserDataAccessObject(usersFile, factory).save(adopter("u1", "alice@example.com", preference));

        final User loaded = new FileUserDataAccessObject(usersFile, factory).getByEmail("alice@example.com");

        assertNotNull(loaded.getPreference());
        assertNull(loaded.getPreference().getPreferredSpecies());
    }

    @Test
    void savingAgainReplacesTheUserAndFreesTheOldEmail() {
        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);
        users.save(adopter("u1", "old@example.com", null));

        users.save(adopter("u1", "new@example.com", null));

        assertFalse(users.existsByEmail("old@example.com"));
        assertNull(users.getByEmail("old@example.com"));
        assertEquals("u1", users.getByEmail("new@example.com").getId());
        assertEquals(1, new JSONArray(readFile()).length());
    }

    @Test
    void usersKeepTheirOrderInTheFile() {
        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);
        users.save(adopter("u2", "bob@example.com", null));
        users.save(adopter("u1", "alice@example.com", null));

        final JSONArray saved = new JSONArray(readFile());

        assertEquals("u2", saved.getJSONObject(0).getString("id"));
        assertEquals("u1", saved.getJSONObject(1).getString("id"));
        assertTrue(saved.getJSONObject(0).isNull("preference"));
    }

    @Test
    void failedSaveKeepsMemoryUnchangedAndLeavesNoTempFile() throws IOException {
        final FileUserDataAccessObject users = new FileUserDataAccessObject(usersFile, factory);
        // A non-empty directory where the file should be makes the final move fail.
        Files.createDirectory(usersFile);
        Files.writeString(usersFile.resolve("blocker.txt"), "x");

        assertThrows(IllegalStateException.class, () -> users.save(adopter("u1", "alice@example.com", null)));

        assertFalse(users.existsById("u1"));
        assertFalse(users.existsByEmail("alice@example.com"));
        try (Stream<Path> files = Files.list(folder)) {
            assertTrue(files.noneMatch(path -> path.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    void saveFailsWhenTheFolderIsGone() throws IOException {
        final Path missingFolder = folder.resolve("gone");
        Files.createDirectory(missingFolder);
        final FileUserDataAccessObject users =
                new FileUserDataAccessObject(missingFolder.resolve("users.json"), factory);
        Files.delete(missingFolder);

        assertThrows(IllegalStateException.class, () -> users.save(adopter("u1", "alice@example.com", null)));
        assertFalse(users.existsById("u1"));
    }

    // ---------- Helpers ----------

    private User adopter(String id, String email, AdopterPreferences preference) {
        return factory.create("Alice", id, email, "hash-" + id, Role.ADOPTER, preference);
    }

    private static JSONObject userJson(String id, String email) {
        return new JSONObject()
                .put("username", "User " + id)
                .put("id", id)
                .put("email", email)
                .put("passwordHash", "hash-" + id)
                .put("role", "ADOPTER")
                .put("preference", JSONObject.NULL);
    }

    private String readFile() {
        try {
            return Files.readString(usersFile);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
