package dev.franprz.battlepass;

import org.yaml.snakeyaml.Yaml;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Loads YAML files from the repository for the parser tests. */
final class YamlFixtures {

    private YamlFixtures() {
    }

    static Path repoRoot() {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null && !Files.exists(directory.resolve("schema/examples"))) {
            directory = directory.getParent();
        }
        if (directory == null) {
            throw new IllegalStateException("could not find schema/examples from the test working directory");
        }
        return directory;
    }

    static Path example(String name) {
        return repoRoot().resolve("schema/examples").resolve(name);
    }

    static Path resource(String name) {
        return Path.of("src/main/resources").resolve(name);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> load(Path path) {
        try (InputStream in = new FileInputStream(path.toFile())) {
            return (Map<String, Object>) new Yaml().load(in);
        } catch (IOException ex) {
            throw new IllegalStateException("could not read " + path, ex);
        }
    }
}
