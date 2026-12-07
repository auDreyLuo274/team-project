package app;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import data_access.RescueGroupsPetDataAccess;

/**
 * Starts PawPortal.
 */
public class Main {

    /** Used when PAWPORTAL_ADMIN_INVITE_CODE is not set, so the team can create admin accounts. */
    private static final String DEFAULT_INVITE_CODE = "pawportal2026";
    /** The saved rescue cats live in the repository so every teammate sees the same listings. */
    private static final Path SAVED_LISTINGS = Path.of("data", "rescuegroups-listings.json");
    private static final String RESCUEGROUPS_KEY = "RESCUEGROUPS_API_KEY";
    private static final String CAT_API_KEY = "THE_CAT_API_KEY";

    /**
     * Returns the folder that holds every saved file: users, pets, preferences and applications.
     *
     * @param configured the folder from PAWPORTAL_DATA_DIR, or null to use ~/.pawportal
     * @return the data folder
     */
    static Path dataDirectory(String configured) {
        if (configured == null || configured.isBlank()) {
            return Path.of(System.getProperty("user.home"), ".pawportal");
        }
        return Path.of(configured.strip());
    }

    /**
     * Returns an API key from the environment, or from config.properties in the project folder when the
     * environment does not set it. IntelliJ run configurations usually start without the shell's variables,
     * so the file lets each teammate keep their keys locally.
     *
     * @param projectDirectory the folder that may hold config.properties
     * @param name the key's name, both as an environment variable and in config.properties
     * @param environmentValue the environment variable's value, or null when it is not set
     * @return the key, or an empty string when neither place sets it
     * @throws IOException if config.properties cannot be read
     */
    static String apiKey(Path projectDirectory, String name, String environmentValue) throws IOException {
        if (environmentValue != null && !environmentValue.isBlank()) {
            return environmentValue.strip();
        }
        final Path config = projectDirectory.resolve("config.properties");
        if (!Files.isRegularFile(config)) {
            return "";
        }
        final Properties settings = new Properties();
        try (Reader reader = Files.newBufferedReader(config)) {
            settings.load(reader);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Could not read the local API configuration.", exception);
        }
        return settings.getProperty(name, "").strip();
    }

    /**
     * Opens the main window.
     *
     * @param args not used
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            final Path dataDirectory = dataDirectory(System.getenv("PAWPORTAL_DATA_DIR"));
            final Path projectDirectory = Path.of(".");
            try {
                final RescueGroupsPetDataAccess listings = new RescueGroupsPetDataAccess(
                        apiKey(projectDirectory, RESCUEGROUPS_KEY, System.getenv(RESCUEGROUPS_KEY)),
                        projectDirectory.resolve(SAVED_LISTINGS));
                final String catApiKey = apiKey(projectDirectory, CAT_API_KEY, System.getenv(CAT_API_KEY));
                final AppBuilder builder = AppBuilder.forDataDirectory(dataDirectory, projectDirectory,
                        DEFAULT_INVITE_CODE, listings, catApiKey);
                final JFrame frame = builder.build();
                frame.setVisible(true);
                builder.loadExternalListings(listings);
                if (listings.isConfigured()) {
                    // Checks once a day; the listings are downloaded again only when the saved copy is a week old.
                    final int daily = Math.toIntExact(Duration.ofDays(1).toMillis());
                    new Timer(daily, event -> builder.loadExternalListings(listings)).start();
                }
            } catch (IOException | IllegalStateException exception) {
                JOptionPane.showMessageDialog(null, "Could not open the local PawPortal configuration or data.",
                        "PawPortal", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
