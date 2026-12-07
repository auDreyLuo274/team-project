package app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainApiKeySettingsTest {
    private static final String RESCUEGROUPS = "RESCUEGROUPS_API_KEY";
    private static final String CAT_API = "THE_CAT_API_KEY";

    @Test
    void usesTheSavedProjectKeyWhenTheEnvironmentIsMissingOrBlank(@TempDir Path directory) throws Exception {
        Files.writeString(directory.resolve("config.properties"), "RESCUEGROUPS_API_KEY=  local-example  \n");

        assertEquals("local-example", Main.apiKey(directory, RESCUEGROUPS, null));
        assertEquals("local-example", Main.apiKey(directory, RESCUEGROUPS, " "));
    }

    @Test
    void prefersTheEnvironmentAndWorksWithoutAFile(@TempDir Path directory) throws Exception {
        assertEquals("", Main.apiKey(directory, RESCUEGROUPS, null));
        Files.writeString(directory.resolve("config.properties"), "RESCUEGROUPS_API_KEY=local-example\n");

        assertEquals("environment-example", Main.apiKey(directory, RESCUEGROUPS, " environment-example "));
    }

    @Test
    void readsEachKeyByItsOwnName(@TempDir Path directory) throws Exception {
        Files.writeString(directory.resolve("config.properties"),
                "RESCUEGROUPS_API_KEY=rescue-example\nTHE_CAT_API_KEY=cat-example\n");

        assertEquals("cat-example", Main.apiKey(directory, CAT_API, null));
        assertEquals("rescue-example", Main.apiKey(directory, RESCUEGROUPS, null));
    }

    @Test
    void returnsBlankForAKeyTheFileDoesNotSet(@TempDir Path directory) throws Exception {
        Files.writeString(directory.resolve("config.properties"), "RESCUEGROUPS_API_KEY=rescue-example\n");

        assertEquals("", Main.apiKey(directory, CAT_API, null));
    }
}
