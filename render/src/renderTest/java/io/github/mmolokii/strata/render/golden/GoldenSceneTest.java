package io.github.mmolokii.strata.render.golden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** Renders every registered scene and compares it with its golden image. */
class GoldenSceneTest {

    /** Add a scene here, then approve its first image with {@code -Pgolden.approve=<name>}. */
    private static final List<Scene> SCENES = List.of(new TriangleScene());

    private static final Set<String> APPROVING =
            Stream.of(System.getProperty("strata.golden.approve", "").split(","))
                    .filter(name -> !name.isBlank())
                    .collect(Collectors.toSet());

    private static final GoldenImages GOLDEN =
            new GoldenImages(
                    directory("strata.golden.dir"), directory("strata.golden.out"), APPROVING);

    @SuppressWarnings("NullAway.Init") // set by start()
    private static OffscreenRenderer renderer;

    @BeforeAll
    static void start() {
        Set<String> unknown = new TreeSet<>(APPROVING);
        unknown.removeAll(sceneNames());
        assertTrue(unknown.isEmpty(), () -> "no scene to approve called " + unknown);
        renderer = new OffscreenRenderer();
        System.out.print(renderer.driver().describe());
    }

    @AfterAll
    static void scenesLeakNothing() {
        if (renderer != null) { // null when start() failed
            assertEquals(List.of(), renderer.shutDown());
        }
    }

    @TestFactory
    Stream<DynamicTest> scenes() {
        return SCENES.stream()
                .map(scene ->
                        dynamicTest(
                                scene.name(),
                                () ->
                                        System.out.println(
                                                GOLDEN.verify(
                                                        scene.name(), renderer.render(scene)))));
    }

    @Test
    void everyGoldenImageHasAScene() throws IOException {
        Set<String> orphans = GOLDEN.names();
        orphans.removeAll(sceneNames());
        assertEquals(Set.of(), orphans, "golden images that no scene uses");
    }

    private static Set<String> sceneNames() {
        return SCENES.stream().map(Scene::name).collect(Collectors.toSet());
    }

    private static Path directory(String property) {
        return Path.of(
                Objects.requireNonNull(
                        System.getProperty(property), property + " is set by :render:renderTest"));
    }
}
